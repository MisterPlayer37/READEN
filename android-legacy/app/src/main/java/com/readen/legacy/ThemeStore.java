package com.readen.legacy;

import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ThemeStore {

    public static class LoadedCustomTheme {
        public final ReadenModels.BookTheme theme;
        public final File rootDir;

        public LoadedCustomTheme(ReadenModels.BookTheme theme, File rootDir) {
            this.theme = theme;
            this.rootDir = rootDir;
        }
    }

    private final File themesRoot;

    public ThemeStore(Context context) {
        this.themesRoot = new File(context.getApplicationContext().getFilesDir(), "themes");
        if (!this.themesRoot.exists()) {
            this.themesRoot.mkdirs();
        }
    }

    public LoadedCustomTheme importFromStream(InputStream input) throws Exception {
        File tempDir = new File(themesRoot, "import_tmp");
        if (tempDir.exists()) {
            ReadenPackageReader.deleteRecursive(tempDir);
        }
        if (!tempDir.mkdirs() && !tempDir.isDirectory()) {
            throw new IOException("Cannot create theme dir");
        }

        String canonicalTemp = tempDir.getCanonicalPath();
        byte[] buffer = new byte[8192];
        ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input));
        try {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    String clean = ReadenPackageReader.normalizeRelPath(entry.getName());
                    File outFile = new File(tempDir, clean);
                    if (!outFile.getCanonicalPath().startsWith(canonicalTemp + File.separator)) {
                        throw new SecurityException("Invalid zip entry: " + entry.getName());
                    }
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    FileOutputStream fos = new FileOutputStream(outFile);
                    try {
                        int n;
                        while ((n = zip.read(buffer)) != -1) {
                            fos.write(buffer, 0, n);
                        }
                    } finally {
                        fos.close();
                    }
                }
                zip.closeEntry();
            }
        } finally {
            zip.close();
        }

        File themeFile = new File(tempDir, "theme.json");
        if (!themeFile.isFile()) {
            throw new IOException("Missing theme.json in .readentheme package");
        }
        ReadenModels.BookTheme theme = ReadenPackageReader.parseTheme(
                new JSONObject(ReadenPackageReader.readFileText(themeFile)));

        if (theme.tilemap != null && theme.tilemap.src != null) {
            if (!ReadenPackageReader.resolveAssetFile(tempDir, theme.tilemap.src).isFile()) {
                throw new IOException("Missing tilemap: " + theme.tilemap.src);
            }
        }
        if (theme.fontFile != null) {
            String lower = theme.fontFile.toLowerCase();
            if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) {
                throw new IOException("Invalid font_file: " + theme.fontFile);
            }
            if (!ReadenPackageReader.resolveAssetFile(tempDir, theme.fontFile).isFile()) {
                throw new IOException("Missing font_file: " + theme.fontFile);
            }
        }

        String safeId = theme.id.replaceAll("[^A-Za-z0-9._-]", "_");
        File destDir = new File(themesRoot, safeId);
        if (destDir.exists()) {
            ReadenPackageReader.deleteRecursive(destDir);
        }
        if (!tempDir.renameTo(destDir)) {
            throw new IOException("Failed to store theme directory");
        }
        return new LoadedCustomTheme(theme, destDir);
    }

    public LoadedCustomTheme loadTheme(String themeId) {
        if (themeId == null || themeId.trim().isEmpty()) return null;
        String safeId = themeId.replaceAll("[^A-Za-z0-9._-]", "_");
        File dir = new File(themesRoot, safeId);
        File themeFile = new File(dir, "theme.json");
        if (!themeFile.isFile()) return null;
        try {
            ReadenModels.BookTheme theme = ReadenPackageReader.parseTheme(
                    new JSONObject(ReadenPackageReader.readFileText(themeFile)));
            return new LoadedCustomTheme(theme, dir);
        } catch (Exception e) {
            return null;
        }
    }
}
