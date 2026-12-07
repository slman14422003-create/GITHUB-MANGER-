package com.ghmanager.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class EditorFiles {
    private EditorFiles() {
    }

    static final int MAX_BYTES = 1536 * 1024;
    static final int MAX_IMAGE_BYTES = 10 * 1024 * 1024;


    static boolean isMarkdown(String path) {
        String l = path.toLowerCase(java.util.Locale.ROOT);
        return l.endsWith(".md") || l.endsWith(".markdown");
    }

    static String resolveRelative(String from, String rel) {
        int q = rel.indexOf('#');
        if (q >= 0) rel = rel.substring(0, q);
        List<String> parts = new ArrayList<>();
        if (!rel.startsWith("/")) {
            int slash = from.lastIndexOf('/');
            if (slash > 0) for (String s : from.substring(0, slash).split("/")) parts.add(s);
        }
        for (String s : rel.split("/")) {
            if (s.isEmpty() || s.equals(".")) continue;
            if (s.equals("..")) {
                if (!parts.isEmpty()) parts.remove(parts.size() - 1);
            } else {
                parts.add(s);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String s : parts) {
            if (sb.length() > 0) sb.append('/');
            sb.append(s);
        }
        return sb.toString();
    }

    static boolean isText(byte[] b) {
        for (int i = 0; i < Math.min(b.length, 8000); i++) {
            if (b[i] == 0) return false;
        }
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    static Bitmap decodeBitmap(byte[] data) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int side = Math.max(o.outWidth, o.outHeight);
            int sample = 1;
            while (side / sample > 2400) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(data, 0, data.length, d);
        } catch (Throwable e) {
            return null;
        }
    }
}
