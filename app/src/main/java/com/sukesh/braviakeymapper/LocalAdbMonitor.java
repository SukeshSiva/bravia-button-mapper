package com.sukesh.braviakeymapper;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;

/**
 * Lightweight local-ADB (127.0.0.1:5555) getevent reader + persistent shell key injector.
 */
public class LocalAdbMonitor {
    private static final String TAG = "BraviaAdbMon";
    private static final int A_CNXN = 0x4e584e43;
    private static final int A_AUTH = 0x48545541;
    private static final int A_OPEN = 0x4e45504f;
    private static final int A_OKAY = 0x59414b4f;
    private static final int A_CLSE = 0x45534c43;
    private static final int A_WRTE = 0x45545257;

    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_SIGNATURE = 2;
    private static final int AUTH_RSAPUBLICKEY = 3;

    private static final byte[] SHA1_DIGEST_INFO = new byte[]{
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private static final Pattern LINE_EV = Pattern.compile(
            "^\\[[^\\]]+\\]\\s+(/dev/input/event\\d+):\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)\\s*$"
    );

    public interface EventCallback {
        void onRawKeyEvent(int scanCode, String hidHex, String keyName, boolean down);
    }

    private final Context ctx;
    private final EventCallback callback;
    private final ExecutorService injectExec = Executors.newSingleThreadExecutor();
    private volatile boolean running = false;
    private volatile String statusText = "Stopped";
    private Thread workerThread;
    private Socket activeSocket;

    // Dedicated persistent shell stream for fast <20ms virtual key injection
    private Socket injectSocket;
    private OutputStream injectOut;
    private InputStream injectIn;
    private int injectLocalId = 1;
    private int injectRemoteId = 0;

    public LocalAdbMonitor(Context ctx, EventCallback callback) {
        this.ctx = ctx.getApplicationContext();
        this.callback = callback;
    }

    public String getStatusText() {
        return statusText;
    }

    public boolean isConnected() {
        return running && activeSocket != null && !activeSocket.isClosed();
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        workerThread = new Thread(this::runLoop, "BraviaAdbGetevent");
        workerThread.start();
    }

    public synchronized void stop() {
        running = false;
        statusText = "Stopped";
        closeQuiet(activeSocket);
        activeSocket = null;
        closeInjector();
        if (workerThread != null) {
            workerThread.interrupt();
            workerThread = null;
        }
    }

    public void injectKey(int androidKeyCode, boolean down) {
        final int linuxCode = MappingStore.toLinuxEvKeyCode(androidKeyCode);
        if (linuxCode <= 0) return;
        injectExec.execute(() -> {
            String cmd = "{\"id\":1,\"command\":\"inject\",\"events\":[1," + linuxCode + "," + (down ? 1 : 0) + ",0,0,0]}\n";
            try {
                sendToShell(cmd);
            } catch (Exception e) {
                Log.w(TAG, "uinput reconnect after error: " + e.getMessage());
                closeInjector();
                try {
                    sendToShell(cmd);
                } catch (Exception ex) {
                    Log.w(TAG, "uinput inject failed", ex);
                }
            }
        });
    }

    public void tapVirtualKey(int androidKeyCode) {
        final int linuxCode = MappingStore.toLinuxEvKeyCode(androidKeyCode);
        if (linuxCode <= 0) return;
        injectExec.execute(() -> {
            String cmd = "{\"id\":1,\"command\":\"inject\",\"events\":[1," + linuxCode + ",1,0,0,0]}\n"
                    + "{\"id\":1,\"command\":\"delay\",\"duration\":45}\n"
                    + "{\"id\":1,\"command\":\"inject\",\"events\":[1," + linuxCode + ",0,0,0,0]}\n";
            try {
                sendToShell(cmd);
            } catch (Exception e) {
                closeInjector();
                try {
                    sendToShell(cmd);
                } catch (Exception ex) {
                    Log.w(TAG, "uinput tap failed", ex);
                }
            }
        });
    }

    private synchronized void sendToShell(String command) throws Exception {
        ensureInjectorOpen();
        writePacket(injectOut, A_WRTE, injectLocalId, injectRemoteId, command.getBytes(StandardCharsets.UTF_8));
    }

    private void ensureInjectorOpen() throws Exception {
        if (injectSocket != null && !injectSocket.isClosed() && injectRemoteId != 0) {
            return;
        }
        closeInjector();
        Socket s = connectAndAuth("host::bravia-uinput");
        OutputStream out = s.getOutputStream();
        InputStream in = s.getInputStream();
        writePacket(out, A_OPEN, injectLocalId, 0, "shell:uinput -\0".getBytes(StandardCharsets.UTF_8));
        int remoteId = 0;
        while (true) {
            Packet p = readPacket(in);
            if (p.cmd == A_OKAY) {
                remoteId = p.arg0;
                break;
            } else if (p.cmd == A_CLSE) {
                s.close();
                throw new IOException("uinput shell closed");
            }
        }
        injectSocket = s;
        injectOut = out;
        injectIn = in;
        injectRemoteId = remoteId;

        String regJson = "{\"id\":1,\"type\":\"uinput\",\"command\":\"register\",\"name\":\"Bravia Virtual Remote\","
                + "\"vid\":4660,\"pid\":22136,\"bus\":\"usb\",\"configuration\":["
                + "{\"type\":100,\"data\":[1]},"
                + "{\"type\":101,\"data\":[63,64,65,66,67,68,87,88,256,257,258,259,260,261,262,263,264,265,266,267,268,269,270,271]}"
                + "]}\n"
                + "{\"id\":1,\"command\":\"delay\",\"duration\":250}\n";
        writePacket(out, A_WRTE, injectLocalId, remoteId, regJson.getBytes(StandardCharsets.UTF_8));

        // Drain shell output quietly in background so ADB stream never stalls on full buffer
        final InputStream drainIn = in;
        final OutputStream drainOut = out;
        final int rId = remoteId;
        new Thread(() -> {
            try {
                while (injectSocket == s && !s.isClosed()) {
                    Packet p = readPacket(drainIn);
                    if (p.cmd == A_WRTE) {
                        writePacket(drainOut, A_OKAY, injectLocalId, rId, new byte[0]);
                    } else if (p.cmd == A_CLSE) {
                        break;
                    }
                }
            } catch (Exception ignored) {}
        }, "BraviaAdbInjectDrain").start();
    }

    private void closeInjector() {
        injectRemoteId = 0;
        closeQuiet(injectSocket);
        injectSocket = null;
        injectOut = null;
        injectIn = null;
    }

    private Socket connectAndAuth(String identity) throws Exception {
        KeyPair kp = loadOrCreateKeys();
        Socket sock = new Socket();
        sock.connect(new InetSocketAddress("127.0.0.1", 5555), 3000);
        InputStream in = sock.getInputStream();
        OutputStream out = sock.getOutputStream();

        writePacket(out, A_CNXN, 0x01000000, 256 * 1024, (identity + "\0").getBytes(StandardCharsets.UTF_8));
        boolean sentSig = false;
        while (true) {
            Packet p = readPacket(in);
            if (p.cmd == A_CNXN) {
                return sock;
            } else if (p.cmd == A_AUTH && p.arg0 == AUTH_TOKEN) {
                if (!sentSig) {
                    sentSig = true;
                    byte[] sig = signToken(kp.getPrivate(), p.payload);
                    writePacket(out, A_AUTH, AUTH_SIGNATURE, 0, sig);
                } else {
                    statusText = "Waiting TV Allow popup...";
                    byte[] pub = encodeAdbPublicKey((RSAPublicKey) kp.getPublic());
                    writePacket(out, A_AUTH, AUTH_RSAPUBLICKEY, 0, pub);
                }
            }
        }
    }

    private void runLoop() {
        while (running) {
            Socket sock = null;
            try {
                statusText = "Connecting 127.0.0.1:5555...";
                sock = connectAndAuth("host::bravia-mapper");
                activeSocket = sock;
                InputStream in = sock.getInputStream();
                OutputStream out = sock.getOutputStream();

                statusText = "Connected (getevent active)";
        ensureInjectorQuiet();
                int localId = 1;
                writePacket(out, A_OPEN, localId, 0, "shell:getevent -lt\0".getBytes(StandardCharsets.UTF_8));

                Map<String, String> lastMscScan = new HashMap<>();
                StringBuilder partial = new StringBuilder();

                while (running) {
                    Packet p = readPacket(in);
                    if (p.cmd == A_WRTE) {
                        writePacket(out, A_OKAY, localId, p.arg0, new byte[0]);
                        String chunk = new String(p.payload, StandardCharsets.UTF_8);
                        partial.append(chunk);
                        int nl;
                        while ((nl = partial.indexOf("\n")) >= 0) {
                            String line = partial.substring(0, nl).trim();
                            partial.delete(0, nl + 1);
                            processGeteventLine(line, lastMscScan);
                        }
                    } else if (p.cmd == A_CLSE) {
                        break;
                    }
                }
            } catch (Exception e) {
                statusText = "ADB disconnected (" + e.getClass().getSimpleName() + ")";
                Log.w(TAG, "ADB monitor error", e);
            } finally {
                closeQuiet(sock);
                activeSocket = null;
            }

            if (running) {
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException ignored) {}
            }
        }
    }

    private void ensureInjectorQuiet() {
        injectExec.execute(() -> {
            try {
                ensureInjectorOpen();
            } catch (Exception e) {
                Log.w(TAG, "uinput pre-register failed: " + e.getMessage());
            }
        });
    }

    private void processGeteventLine(String line, Map<String, String> lastMscScan) {
        Matcher m = LINE_EV.matcher(line);
        if (!m.matches()) return;
        String dev = m.group(1);
        String type = m.group(2);
        String codeStr = m.group(3);
        String valStr = m.group(4);

        if ("EV_MSC".equals(type) && "MSC_SCAN".equals(codeStr)) {
            lastMscScan.put(dev, "0x" + valStr.toLowerCase());
            return;
        }
        if ("EV_KEY".equals(type)) {
            boolean isDown = "DOWN".equals(valStr) || "00000001".equals(valStr);
            boolean isUp = "UP".equals(valStr) || "00000000".equals(valStr);
            if (!isDown && !isUp) return;

            int scanCode = parseEvKeyCode(codeStr, lastMscScan.get(dev));
            String hid = lastMscScan.getOrDefault(dev, "");
            if (scanCode > 0 && !MappingStore.isVirtualLinuxScanCode(scanCode)) {
                callback.onRawKeyEvent(scanCode, hid, codeStr, isDown);
            }
        }
    }

    private static int parseEvKeyCode(String codeStr, String mscScanHex) {
        try {
            if (codeStr.matches("[0-9a-fA-F]{4}")) {
                return Integer.parseInt(codeStr, 16);
            }
        } catch (Exception ignored) {}
        if (mscScanHex != null && mscScanHex.startsWith("0x000c")) {
            try {
                return Integer.parseInt(mscScanHex.substring(6), 16);
            } catch (Exception ignored) {}
        }
        return 0;
    }

    private static final class Packet {
        final int cmd, arg0, arg1;
        final byte[] payload;
        Packet(int cmd, int arg0, int arg1, byte[] payload) {
            this.cmd = cmd; this.arg0 = arg0; this.arg1 = arg1; this.payload = payload;
        }
    }

    private static void writePacket(OutputStream out, int cmd, int arg0, int arg1, byte[] data) throws IOException {
        int sum = 0;
        for (byte b : data) sum += (b & 0xFF);
        ByteBuffer hdr = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(cmd);
        hdr.putInt(arg0);
        hdr.putInt(arg1);
        hdr.putInt(data.length);
        hdr.putInt(sum);
        hdr.putInt(cmd ^ 0xFFFFFFFF);
        out.write(hdr.array());
        if (data.length > 0) out.write(data);
        out.flush();
    }

    private static Packet readPacket(InputStream in) throws IOException {
        byte[] hdrBytes = readExact(in, 24);
        ByteBuffer hdr = ByteBuffer.wrap(hdrBytes).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = hdr.getInt();
        int arg0 = hdr.getInt();
        int arg1 = hdr.getInt();
        int len = hdr.getInt();
        hdr.getInt();
        hdr.getInt();
        byte[] data = len > 0 ? readExact(in, len) : new byte[0];
        return new Packet(cmd, arg0, arg1, data);
    }

    private static byte[] readExact(InputStream in, int n) throws IOException {
        byte[] buf = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r < 0) throw new IOException("EOF");
            off += r;
        }
        return buf;
    }

    private KeyPair loadOrCreateKeys() throws Exception {
        File privFile = new File(ctx.getFilesDir(), "adbkey.pk8");
        File pubFile = new File(ctx.getFilesDir(), "adbkey.x509");
        if (privFile.exists() && pubFile.exists()) {
            byte[] privBytes = readFile(privFile);
            byte[] pubBytes = readFile(pubFile);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return new KeyPair(
                    kf.generatePublic(new X509EncodedKeySpec(pubBytes)),
                    kf.generatePrivate(new PKCS8EncodedKeySpec(privBytes))
            );
        }
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair kp = gen.generateKeyPair();
        writeFile(privFile, kp.getPrivate().getEncoded());
        writeFile(pubFile, kp.getPublic().getEncoded());
        return kp;
    }

    private static byte[] signToken(PrivateKey priv, byte[] token) throws Exception {
        byte[] msg = new byte[SHA1_DIGEST_INFO.length + token.length];
        System.arraycopy(SHA1_DIGEST_INFO, 0, msg, 0, SHA1_DIGEST_INFO.length);
        System.arraycopy(token, 0, msg, SHA1_DIGEST_INFO.length, token.length);
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, priv);
        return cipher.doFinal(msg);
    }

    private static byte[] encodeAdbPublicKey(RSAPublicKey pub) {
        final int words = 64;
        BigInteger n = pub.getModulus();
        BigInteger r = BigInteger.ONE.shiftLeft(32);
        BigInteger rr = BigInteger.ONE.shiftLeft(2048 * 2).mod(n);
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        long n0inv = r32.subtract(n.mod(r32).modInverse(r32)).longValue();

        ByteBuffer buf = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(words);
        buf.putInt((int) n0inv);

        BigInteger nTmp = n;
        for (int i = 0; i < words; i++) {
            buf.putInt(nTmp.mod(r).intValue());
            nTmp = nTmp.shiftRight(32);
        }
        BigInteger rrTmp = rr;
        for (int i = 0; i < words; i++) {
            buf.putInt(rrTmp.mod(r).intValue());
            rrTmp = rrTmp.shiftRight(32);
        }
        buf.putInt(pub.getPublicExponent().intValue());

        String b64 = Base64.encodeToString(buf.array(), Base64.NO_WRAP);
        return (b64 + " bravia-mapper@tv\0").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] readFile(File f) throws IOException {
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[1024];
            int r;
            while ((r = fis.read(buf)) >= 0) bos.write(buf, 0, r);
            return bos.toByteArray();
        }
    }

    private static void writeFile(File f, byte[] data) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(data);
        }
    }

    private static void closeQuiet(Socket s) {
        if (s != null) {
            try { s.close(); } catch (Exception ignored) {}
        }
    }
}
