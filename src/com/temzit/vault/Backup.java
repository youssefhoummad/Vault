package com.temzit.vault;

import java.io.*;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypted container: "WTHQ1" | salt(16) | nonce(8) | chunks.
 * Key = PBKDF2-HMAC-SHA256(password, salt, 200000) 256 bit.
 * Each chunk = int length | AES-256-GCM(ciphertext+tag); IV = nonce(8) + chunk counter(4);
 * AAD = 1 byte (1 for the last chunk, 0 otherwise) so truncation is detected.
 */
public class Backup {
    static final byte[] MAGIC = {'W', 'T', 'H', 'Q', '1'};
    static final int CHUNK = 65536, ITER = 200000;

    public static class BadPassword extends IOException {
        BadPassword() { super("bad password or corrupt file"); }
    }

    static SecretKey derive(char[] pw, byte[] salt) throws GeneralSecurityException {
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] k = f.generateSecret(new PBEKeySpec(pw, salt, ITER, 256)).getEncoded();
        return new SecretKeySpec(k, "AES");
    }

    static byte[] iv(byte[] nonce, int idx) {
        byte[] iv = new byte[12];
        System.arraycopy(nonce, 0, iv, 0, 8);
        iv[8] = (byte) (idx >>> 24); iv[9] = (byte) (idx >>> 16); iv[10] = (byte) (idx >>> 8); iv[11] = (byte) idx;
        return iv;
    }

    public static OutputStream encrypt(OutputStream out, char[] pw) throws IOException {
        try {
            SecureRandom r = new SecureRandom();
            byte[] salt = new byte[16], nonce = new byte[8];
            r.nextBytes(salt); r.nextBytes(nonce);
            out.write(MAGIC); out.write(salt); out.write(nonce);
            return new ChunkOut(out, derive(pw, salt), nonce);
        } catch (GeneralSecurityException e) { throw new IOException(e); }
    }

    public static InputStream decrypt(InputStream in, char[] pw) throws IOException {
        try {
            byte[] m = new byte[5], salt = new byte[16], nonce = new byte[8];
            readFully(in, m); readFully(in, salt); readFully(in, nonce);
            if (!java.util.Arrays.equals(m, MAGIC)) throw new IOException("not a backup file");
            return new ChunkIn(in, derive(pw, salt), nonce);
        } catch (GeneralSecurityException e) { throw new IOException(e); }
    }

    static void readFully(InputStream in, byte[] b) throws IOException {
        int o = 0;
        while (o < b.length) { int n = in.read(b, o, b.length - o); if (n < 0) throw new EOFException(); o += n; }
    }

    static class ChunkOut extends OutputStream {
        final OutputStream out; final SecretKey key; final byte[] nonce;
        final byte[] buf = new byte[CHUNK]; int n = 0, idx = 0; boolean closed;
        ChunkOut(OutputStream o, SecretKey k, byte[] nonce) { out = o; key = k; this.nonce = nonce; }
        void emit(boolean last) throws IOException {
            try {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv(nonce, idx++)));
                c.updateAAD(new byte[]{(byte) (last ? 1 : 0)});
                byte[] ct = c.doFinal(buf, 0, n);
                n = 0;
                out.write(new byte[]{(byte) (ct.length >>> 24), (byte) (ct.length >>> 16), (byte) (ct.length >>> 8), (byte) ct.length});
                out.write(ct);
            } catch (GeneralSecurityException e) { throw new IOException(e); }
        }
        @Override public void write(int b) throws IOException {
            if (n == CHUNK) emit(false);
            buf[n++] = (byte) b;
        }
        @Override public void write(byte[] b, int off, int len) throws IOException {
            while (len > 0) {
                if (n == CHUNK) emit(false);
                int k = Math.min(len, CHUNK - n);
                System.arraycopy(b, off, buf, n, k);
                n += k; off += k; len -= k;
            }
        }
        @Override public void close() throws IOException {
            if (closed) return;
            closed = true;
            emit(true);
            out.flush();
            out.close();
        }
    }

    static class ChunkIn extends InputStream {
        final InputStream in; final SecretKey key; final byte[] nonce;
        byte[] cur = new byte[0]; int pos = 0, idx = 0; boolean last, first = true;
        ChunkIn(InputStream i, SecretKey k, byte[] nonce) { in = i; key = k; this.nonce = nonce; }
        boolean next() throws IOException {
            if (last) return false;
            byte[] h = new byte[4];
            try { readFully(in, h); } catch (EOFException e) { throw new IOException("truncated backup"); }
            int len = ((h[0] & 255) << 24) | ((h[1] & 255) << 16) | ((h[2] & 255) << 8) | (h[3] & 255);
            if (len < 16 || len > CHUNK + 16) throw first ? new BadPassword() : new IOException("corrupt backup");
            byte[] ct = new byte[len];
            try { readFully(in, ct); } catch (EOFException e) { throw new IOException("truncated backup"); }
            byte[] pt = null;
            for (int a = 0; a < 2 && pt == null; a++) {
                try {
                    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                    c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv(nonce, idx)));
                    c.updateAAD(new byte[]{(byte) a});
                    pt = c.doFinal(ct);
                    last = a == 1;
                } catch (GeneralSecurityException e) { /* try other flag */ }
            }
            if (pt == null) throw first ? new BadPassword() : new IOException("corrupt backup");
            first = false; idx++; cur = pt; pos = 0;
            return true;
        }
        @Override public int read() throws IOException {
            while (pos >= cur.length) { if (!next()) return -1; }
            return cur[pos++] & 255;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            while (pos >= cur.length) { if (!next()) return -1; }
            int k = Math.min(len, cur.length - pos);
            System.arraycopy(cur, pos, b, off, k);
            pos += k;
            return k;
        }
        @Override public void close() throws IOException { in.close(); }
    }
}
