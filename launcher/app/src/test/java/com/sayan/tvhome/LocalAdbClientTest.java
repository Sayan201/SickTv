package com.sayan.tvhome;

import org.junit.Test;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LocalAdbClientTest {

    @Test
    public void keyPairPersistsAndEncodesValidAdbPublicKey() throws Exception {
        File dir = Files.createTempDirectory("adb-key-test").toFile();
        try {
            KeyPair first = LocalAdbClient.loadOrCreateKeyPair(dir);
            KeyPair second = LocalAdbClient.loadOrCreateKeyPair(dir);
            assertArrayEquals(first.getPublic().getEncoded(), second.getPublic().getEncoded());
            assertArrayEquals(first.getPrivate().getEncoded(), second.getPrivate().getEncoded());

            RSAPublicKey pub = (RSAPublicKey) first.getPublic();
            byte[] encoded = LocalAdbClient.encodeAdbPublicKey(pub, "sicktv-launcher@tv");
            assertEquals(0, encoded[encoded.length - 1]);
            String text = new String(encoded, 0, encoded.length - 1, StandardCharsets.US_ASCII);
            assertTrue(text.endsWith(" sicktv-launcher@tv"));
            byte[] raw = Base64.getDecoder().decode(text.substring(0, text.indexOf(' ')));
            assertEquals(524, raw.length);

            ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            assertEquals(64, buf.getInt());
            int n0inv = buf.getInt();
            byte[] nLe = new byte[256];
            buf.get(nLe);
            byte[] rrLe = new byte[256];
            buf.get(rrLe);
            int exp = buf.getInt();
            assertEquals(pub.getPublicExponent().intValue(), exp);

            BigInteger nDecoded = leBytesToBigInt(nLe);
            assertEquals(pub.getModulus(), nDecoded);
            BigInteger r32 = BigInteger.ONE.shiftLeft(32);
            assertEquals(r32.subtract(nDecoded.mod(r32).modInverse(r32)).intValue(), n0inv);
            assertEquals(BigInteger.ONE.shiftLeft(4096).mod(nDecoded), leBytesToBigInt(rrLe));
        } finally {
            for (File f : dir.listFiles()) f.delete();
            dir.delete();
        }
    }

    @Test
    public void tokenSignatureVerifiesAsPkcs1v15Sha1DigestInfo() throws Exception {
        File dir = Files.createTempDirectory("adb-sig-test").toFile();
        try {
            KeyPair kp = LocalAdbClient.loadOrCreateKeyPair(dir);
            RSAPublicKey pub = (RSAPublicKey) kp.getPublic();
            RSAPrivateKey priv = (RSAPrivateKey) kp.getPrivate();

            byte[] token = new byte[20];
            for (int i = 0; i < token.length; i++) token[i] = (byte) (i * 7 + 3);
            byte[] sig = LocalAdbClient.signToken(priv, token);
            assertEquals(256, sig.length);

            BigInteger recovered = new BigInteger(1, sig).modPow(pub.getPublicExponent(), pub.getModulus());
            byte[] em = recovered.toByteArray();
            // Leading 0x00 is omitted by BigInteger.toByteArray()
            assertEquals(255, em.length);
            assertEquals(0x01, em[0] & 0xff);
            int padEnd = 1;
            while (em[padEnd] == (byte) 0xff) padEnd++;
            assertEquals(0x00, em[padEnd]);
            byte[] digestInfoAndToken = Arrays.copyOfRange(em, padEnd + 1, em.length);
            byte[] expected = new byte[LocalAdbClient.SHA1_DIGEST_INFO_PREFIX.length + token.length];
            System.arraycopy(LocalAdbClient.SHA1_DIGEST_INFO_PREFIX, 0, expected, 0, LocalAdbClient.SHA1_DIGEST_INFO_PREFIX.length);
            System.arraycopy(token, 0, expected, LocalAdbClient.SHA1_DIGEST_INFO_PREFIX.length, token.length);
            assertArrayEquals(expected, digestInfoAndToken);
        } finally {
            for (File f : dir.listFiles()) f.delete();
            dir.delete();
        }
    }

    @Test
    public void parseDataFreeKbAndTrimErrors() {
        String df = "Filesystem     1K-blocks    Used Available Use% Mounted on\n"
                + "/dev/block/dm-5  8192000 5192000   3000000  64% /data\n";
        assertEquals(3_000_000L, LocalAdbClient.parseDataFreeKb(df));
        String wrapped = "Filesystem     1K-blocks    Used Available Use% Mounted on\n"
                + "/dev/block/platform/soc/very-long-name\n"
                + "                4096000 2500000   1596000  61% /data\n";
        assertEquals(1_596_000L, LocalAdbClient.parseDataFreeKb(wrapped));
        assertEquals(-1L, LocalAdbClient.parseDataFreeKb(""));

        assertFalse(LocalAdbClient.isTrimError(""));
        assertTrue(LocalAdbClient.isTrimError("SecurityException: Neither user ..."));
        assertTrue(LocalAdbClient.isTrimError("Error: unknown command"));
        assertTrue(LocalAdbClient.isTrimError("Permission denial: can't trim"));
    }

    @Test
    public void mockLoopbackHandshakeAndShellRoundTrip() throws Exception {
        File dir = Files.createTempDirectory("adb-loopback-test").toFile();
        ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        AtomicBoolean prompted = new AtomicBoolean(false);
        Thread mockDaemon = new Thread(() -> {
            try (Socket s = server.accept()) {
                DataInputStream in = new DataInputStream(s.getInputStream());
                OutputStream out = s.getOutputStream();

                // 1. Expect CNXN
                int[] cnxn = readFrame(in);
                assertEquals(LocalAdbClient.A_CNXN, cnxn[0]);

                // 2. Send AUTH TOKEN
                byte[] token = "01234567890123456789".getBytes(StandardCharsets.US_ASCII);
                writeFrame(out, LocalAdbClient.A_AUTH, LocalAdbClient.AUTH_TOKEN, 0, token);

                // 3. Receive SIGNATURE, reject once to force RSAPUBLICKEY flow
                int[] sigMsg = readFrame(in);
                assertEquals(LocalAdbClient.A_AUTH, sigMsg[0]);
                assertEquals(LocalAdbClient.AUTH_SIGNATURE, sigMsg[1]);
                writeFrame(out, LocalAdbClient.A_AUTH, LocalAdbClient.AUTH_TOKEN, 0, token);

                // 4. Receive RSAPUBLICKEY, accept with CNXN
                int[] pubMsg = readFrame(in);
                assertEquals(LocalAdbClient.A_AUTH, pubMsg[0]);
                assertEquals(LocalAdbClient.AUTH_RSAPUBLICKEY, pubMsg[1]);
                writeFrame(out, LocalAdbClient.A_CNXN, LocalAdbClient.A_VERSION, 4096,
                        "device::ro.product.name=test;\0".getBytes(StandardCharsets.UTF_8));

                // 5. Handle OPEN shell:pm trim-caches 999G 2>&1
                int[] open = readFrame(in);
                assertEquals(LocalAdbClient.A_OPEN, open[0]);
                int clientId = open[1];
                int serverId = 99;
                writeFrame(out, LocalAdbClient.A_OKAY, serverId, clientId, new byte[0]);
                writeFrame(out, LocalAdbClient.A_WRTE, serverId, clientId, "ok\n".getBytes(StandardCharsets.UTF_8));
                int[] okay = readFrame(in);
                assertEquals(LocalAdbClient.A_OKAY, okay[0]);
                assertEquals(clientId, okay[1]);
                assertEquals(serverId, okay[2]);
                writeFrame(out, LocalAdbClient.A_CLSE, serverId, clientId, new byte[0]);
                readFrame(in); // client CLSE ack
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
        mockDaemon.start();
        try {
            KeyPair kp = LocalAdbClient.loadOrCreateKeyPair(dir);
            try (LocalAdbClient client = LocalAdbClient.connect(
                    "127.0.0.1",
                    server.getLocalPort(),
                    2_000,
                    5_000,
                    kp,
                    () -> prompted.set(true)
            )) {
                assertTrue(prompted.get());
                assertEquals("ok\n", client.shell("pm trim-caches 999G 2>&1"));
            }
            mockDaemon.join(5_000);
            assertFalse(mockDaemon.isAlive());
        } finally {
            server.close();
            for (File f : dir.listFiles()) f.delete();
            dir.delete();
        }
    }

    private static BigInteger leBytesToBigInt(byte[] le) {
        byte[] be = new byte[le.length + 1];
        for (int i = 0; i < le.length; i++) {
            be[le.length - i] = le[i];
        }
        return new BigInteger(be);
    }

    private static int[] readFrame(DataInputStream in) throws IOException {
        byte[] hdr = new byte[24];
        in.readFully(hdr);
        ByteBuffer b = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = b.getInt();
        int arg0 = b.getInt();
        int arg1 = b.getInt();
        int len = b.getInt();
        b.getInt();
        b.getInt();
        if (len > 0) {
            byte[] data = new byte[len];
            in.readFully(data);
        }
        return new int[]{cmd, arg0, arg1, len};
    }

    private static void writeFrame(OutputStream out, int cmd, int arg0, int arg1, byte[] data) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(cmd).putInt(arg0).putInt(arg1).putInt(data.length).putInt(LocalAdbClient.checksum(data)).putInt(cmd ^ 0xffffffff);
        out.write(b.array());
        if (data.length > 0) out.write(data);
        out.flush();
    }
}
