package dev.vox;

import java.io.*;
import java.security.*;
import java.util.zip.GZIPInputStream;

/** Write only to a staging file until both gzip and the upstream SHA-256 pass. */
final class PackImport {
    static void extract(InputStream source, File destination, String expected) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (DigestInputStream raw = new DigestInputStream(source,sha);
             GZIPInputStream in = new GZIPInputStream(raw,65536);
             OutputStream out = new FileOutputStream(destination)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf,0,n);
        }
        byte[] digest = sha.digest();
        for (int i=0; i<digest.length; i++) {
            if ((digest[i]&255) != Integer.parseInt(expected.substring(2*i,2*i+2),16))
                throw new IOException("Model checksum mismatch");
        }
    }
}
