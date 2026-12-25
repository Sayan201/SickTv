package com.sayan.tvhome;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Minimal pure-Java classic ADB TCP client for local loopback commands (e.g. {@code 127.0.0.1:5555}).
 * Keeps zero external dependencies so the launcher APK stays small and R8-friendly.
 */
final class LocalAdbClient implements Closeable {

    static final String DEFAULT_HOST = "127.0.0.1";
    static final int DEFAULT_PORT = 5555;
    static final int DEFAULT_CONNECT_TIMEOUT_MS = 1_200;
    static final int DEFAULT_AUTH_TIMEOUT_MS = 20_000;
    static final int DEFAULT_IO_TIMEOUT_MS = 10_000;
    static final String KEY_NAME = "sicktv-launcher@tv";

    static final int A_CNXN = 0x4e584e43;
    static final int A_AUTH = 0x48545541;
    static final int A_OPEN = 0x4e45504f;
    static final int A_OKAY = 0x59414b4f;
    static final int A_WRTE = 0x45545257;
    static final int A_CLSE = 0x45534c43;

    static final int A_VERSION = 0x01000000;
    static final int MAX_DATA = 64 * 1024;
    static final int MAX_RECEIVE_BYTES = 1024 * 1024;
    static final int MAX_SHELL_OUTPUT_BYTES = 256 * 1024;

    static final int AUTH_TOKEN = 1;
    static final int AUTH_SIGNATURE = 2;
    static final int AUTH_RSAPUBLICKEY = 3;

    private static final int RSA_KEY_BITS = 2048;
    private static final int RSA_MODULUS_WORDS = RSA_KEY_BITS / 32;
    private static final int RSA_MODULUS_BYTES = RSA_KEY_BITS / 8;
    private static final String PRIV_FILE = "adb_key.pk8";
    private static final String PUB_FILE = "adb_key.x509";

    /** ASN.1 DER DigestInfo prefix for SHA-1 (RFC 8017 Section 9.2). */
    static final byte[] SHA1_DIGEST_INFO_PREFIX = new byte[]{
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    static final class Message {
        final int command;
        final int arg0;
        final int arg1;
        final byte[] data;

        Message(int command, int arg0, int arg1, byte[] data) {
            this.command = command;
            this.arg0 = arg0;
            this.arg1 = arg1;
            this.data = data != null ? data : new byte[0];
        }
    }

    private final Socket socket;
    private final DataInputStream in;
    private final OutputStream out;
    private int nextLocalId = 1;

    private LocalAdbClient(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new DataInputStream(socket.getInputStream());
        this.out = socket.getOutputStream();
    }

    static LocalAdbClient connect(
            String host,
            int port,
            int connectTimeoutMs,
            int authTimeoutMs,
            KeyPair keys,
            Runnable onAuthPrompt
    ) throws IOException {
        if (!(keys.getPrivate() instanceof RSAPrivateKey) || !(keys.getPublic() instanceof RSAPublicKey)) {
            throw new IOException("ADB requires an RSA key pair");
        }
        Socket socket = new Socket();
        try {
            socket.setTcpNoDelay(true);
            socket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            socket.setSoTimeout(5_000);
            LocalAdbClient client = new LocalAdbClient(socket);
            client.handshake((RSAPrivateKey) keys.getPrivate(), (RSAPublicKey) keys.getPublic(), authTimeoutMs, onAuthPrompt);
            socket.setSoTimeout(DEFAULT_IO_TIMEOUT_MS);
            return client;
        } catch (IOException | RuntimeException e) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
            throw e;
        }
    }

    private void handshake(
            RSAPrivateKey privateKey,
            RSAPublicKey publicKey,
            int authTimeoutMs,
            Runnable onAuthPrompt
    ) throws IOException {
        writeMessage(A_CNXN, A_VERSION, MAX_DATA, "host::\0".getBytes(StandardCharsets.UTF_8));
        boolean sentSignature = false;
        boolean sentPublicKey = false;
        for (int i = 0; i < 8; i++) {
            Message msg = readMessage();
            if (msg.command == A_CNXN) {
                return;
            }
            if (msg.command != A_AUTH || msg.arg0 != AUTH_TOKEN) {
                throw new IOException("Unexpected ADB handshake command: 0x" + Integer.toHexString(msg.command));
            }
            if (!sentSignature) {
                byte[] sig = signToken(privateKey, msg.data);
                writeMessage(A_AUTH, AUTH_SIGNATURE, 0, sig);
                sentSignature = true;
            } else if (!sentPublicKey) {
                if (onAuthPrompt != null) {
                    onAuthPrompt.run();
                }
                socket.setSoTimeout(authTimeoutMs);
                byte[] pubKey = encodeAdbPublicKey(publicKey, KEY_NAME);
                writeMessage(A_AUTH, AUTH_RSAPUBLICKEY, 0, pubKey);
                sentPublicKey = true;
            } else {
                throw new IOException("ADB authentication rejected");
            }
        }
        throw new IOException("ADB handshake did not complete");
    }

    String shell(String command) throws IOException {
        int localId = nextLocalId++;
        byte[] payload = ("shell:" + command + "\0").getBytes(StandardCharsets.UTF_8);
        writeMessage(A_OPEN, localId, 0, payload);

        int remoteId = 0;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        while (true) {
            Message msg = readMessage();
            if (msg.arg1 != localId) {
                continue;
            }
            if (msg.command == A_OKAY) {
                if (remoteId == 0) {
                    remoteId = msg.arg0;
                }
            } else if (msg.command == A_WRTE) {
                if (remoteId == 0) {
                    remoteId = msg.arg0;
                }
                int remaining = MAX_SHELL_OUTPUT_BYTES - output.size();
                if (remaining > 0 && msg.data.length > 0) {
                    output.write(msg.data, 0, Math.min(remaining, msg.data.length));
                }
                writeMessage(A_OKAY, localId, msg.arg0, null);
            } else if (msg.command == A_CLSE) {
                if (msg.arg0 != 0) {
                    writeMessage(A_CLSE, localId, msg.arg0, null);
                }
                if (remoteId == 0 && output.size() == 0) {
                    throw new IOException("ADB refused shell stream");
                }
                return output.toString(StandardCharsets.UTF_8.name());
            }
        }
    }

    private void writeMessage(int command, int arg0, int arg1, byte[] data) throws IOException {
        byte[] payload = data != null ? data : new byte[0];
        ByteBuffer header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(command);
        header.putInt(arg0);
        header.putInt(arg1);
        header.putInt(payload.length);
        header.putInt(checksum(payload));
        header.putInt(command ^ 0xffffffff);
        synchronized (out) {
            out.write(header.array());
            if (payload.length > 0) {
                out.write(payload);
            }
            out.flush();
        }
    }

    private Message readMessage() throws IOException {
        byte[] headerBytes = new byte[24];
        in.readFully(headerBytes);
        ByteBuffer header = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN);
        int command = header.getInt();
        int arg0 = header.getInt();
        int arg1 = header.getInt();
        int dataLength = header.getInt();
        header.getInt(); // checksum (omitted/ignored on protocol 0x01000001)
        int magic = header.getInt();
        if (magic != (command ^ 0xffffffff)) {
            throw new IOException("Invalid ADB message magic");
        }
        if (dataLength < 0 || dataLength > MAX_RECEIVE_BYTES) {
            throw new IOException("Invalid ADB payload size: " + dataLength);
        }
        byte[] data = new byte[dataLength];
        if (dataLength > 0) {
            in.readFully(data);
        }
        return new Message(command, arg0, arg1, data);
    }

    static int checksum(byte[] data) {
        int sum = 0;
        for (byte b : data) {
            sum += (b & 0xff);
        }
        return sum;
    }

    /**
     * Signs a raw 20-byte ADB AUTH token using PKCS#1 v1.5 type 1 padding with the SHA-1 DigestInfo
     * prefix and raw RSA modular exponentiation (without hashing the token a second time).
     */
    static byte[] signToken(RSAPrivateKey privateKey, byte[] token) throws IOException {
        int keyBytes = (privateKey.getModulus().bitLength() + 7) / 8;
        int payloadLen = SHA1_DIGEST_INFO_PREFIX.length + token.length;
        int padLen = keyBytes - payloadLen - 3;
        if (padLen < 8) {
            throw new IOException("RSA key too short for ADB token signature");
        }
        byte[] em = new byte[keyBytes];
        em[0] = 0x00;
        em[1] = 0x01;
        for (int i = 2; i < 2 + padLen; i++) {
            em[i] = (byte) 0xff;
        }
        em[2 + padLen] = 0x00;
        System.arraycopy(SHA1_DIGEST_INFO_PREFIX, 0, em, 3 + padLen, SHA1_DIGEST_INFO_PREFIX.length);
        System.arraycopy(token, 0, em, 3 + padLen + SHA1_DIGEST_INFO_PREFIX.length, token.length);

        BigInteger sig = new BigInteger(1, em).modPow(privateKey.getPrivateExponent(), privateKey.getModulus());
        return toFixedBigEndian(sig, keyBytes);
    }

    /**
     * Encodes an RSA-2048 public key in Android adbd's {@code RSAPublicKey} binary format,
     * Base64-encoded with trailing {@code " <name>\0"}.
     */
    static byte[] encodeAdbPublicKey(RSAPublicKey publicKey, String name) throws IOException {
        BigInteger n = publicKey.getModulus();
        if (n.bitLength() != RSA_KEY_BITS) {
            throw new IOException("Expected 2048-bit RSA key, got " + n.bitLength());
        }
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger n0inv = r32.subtract(n.mod(r32).modInverse(r32));
        BigInteger rr = BigInteger.ONE.shiftLeft(RSA_KEY_BITS * 2).mod(n);

        ByteBuffer buf = ByteBuffer.allocate(4 + 4 + RSA_MODULUS_BYTES + RSA_MODULUS_BYTES + 4)
                .order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(RSA_MODULUS_WORDS);
        buf.putInt(n0inv.intValue());
        buf.put(toFixedLittleEndian(n, RSA_MODULUS_BYTES));
        buf.put(toFixedLittleEndian(rr, RSA_MODULUS_BYTES));
        buf.putInt(publicKey.getPublicExponent().intValue());

        String encoded = Base64.getEncoder().encodeToString(buf.array()) + " " + name + "\0";
        return encoded.getBytes(StandardCharsets.US_ASCII);
    }

    static KeyPair loadOrCreateKeyPair(File keyDir) throws IOException {
        File privFile = new File(keyDir, PRIV_FILE);
        File pubFile = new File(keyDir, PUB_FILE);
        if (privFile.isFile() && pubFile.isFile()) {
            try {
                KeyFactory kf = KeyFactory.getInstance("RSA");
                RSAPrivateKey priv = (RSAPrivateKey) kf.generatePrivate(new PKCS8EncodedKeySpec(readFile(privFile)));
                RSAPublicKey pub = (RSAPublicKey) kf.generatePublic(new X509EncodedKeySpec(readFile(pubFile)));
                if (pub.getModulus().bitLength() == RSA_KEY_BITS) {
                    return new KeyPair(pub, priv);
                }
            } catch (GeneralSecurityException | IOException ignored) {
                // Regenerate below if the persisted key was corrupted.
            }
        }
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(RSA_KEY_BITS);
            KeyPair kp = gen.generateKeyPair();
            if (!keyDir.exists() && !keyDir.mkdirs()) {
                throw new IOException("Could not create ADB key directory");
            }
            writePrivateFile(privFile, kp.getPrivate().getEncoded());
            writePrivateFile(pubFile, kp.getPublic().getEncoded());
            return kp;
        } catch (GeneralSecurityException e) {
            throw new IOException("Could not generate ADB RSA key pair", e);
        }
    }

    /**
     * Parses free KB ({@code totalKb - usedKb}) from {@code df -k /data}, matching the companion app.
     * Returns {@code -1} when output cannot be parsed.
     */
    static long parseDataFreeKb(String dfOutput) {
        if (dfOutput == null || dfOutput.isEmpty()) return -1L;
        String[] lines = dfOutput.split("\\r?\\n");
        if (lines.length < 2) return -1L;
        long totalKb = -1L;
        long usedKb = -1L;
        for (int i = 1; i < lines.length; i++) {
            String[] tokens = lines[i].trim().split("\\s+");
            for (String token : tokens) {
                if (token.isEmpty()) continue;
                try {
                    long value = Long.parseLong(token);
                    if (totalKb < 0) {
                        totalKb = value;
                    } else {
                        usedKb = value;
                        return Math.max(0L, totalKb - usedKb);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1L;
    }

    static boolean isTrimError(String output) {
        if (output == null) return false;
        String lower = output.toLowerCase(java.util.Locale.US);
        return lower.contains("exception")
                || lower.contains("error")
                || lower.contains("permission denial")
                || lower.contains("not allowed");
    }

    private static byte[] toFixedBigEndian(BigInteger value, int length) {
        byte[] raw = value.toByteArray();
        byte[] out = new byte[length];
        int srcPos = 0;
        while (srcPos < raw.length - 1 && raw[srcPos] == 0) {
            srcPos++;
        }
        int count = Math.min(raw.length - srcPos, length);
        System.arraycopy(raw, raw.length - count, out, length - count, count);
        return out;
    }

    private static byte[] toFixedLittleEndian(BigInteger value, int length) {
        byte[] raw = value.toByteArray();
        byte[] out = new byte[length];
        int srcStart = 0;
        while (srcStart < raw.length - 1 && raw[srcStart] == 0) {
            srcStart++;
        }
        int count = Math.min(raw.length - srcStart, length);
        for (int i = 0; i < count; i++) {
            out[i] = raw[raw.length - 1 - i];
        }
        return out;
    }

    private static byte[] readFile(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        }
    }

    private static void writePrivateFile(File target, byte[] bytes) throws IOException {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(bytes);
            fos.flush();
        }
        tmp.setReadable(false, false);
        tmp.setReadable(true, true);
        tmp.setWritable(false, false);
        tmp.setWritable(true, true);
        if (!tmp.renameTo(target)) {
            target.delete();
            if (!tmp.renameTo(target)) {
                tmp.delete();
                throw new IOException("Could not save " + target.getName());
            }
        }
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}
