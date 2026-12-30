package com.slaratro.trajano.items.service;

import com.slaratro.trajano.items.TrajanoItemsPlugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Genera la estructura base de Resource Pack (para texturas .png y modelos 3D de Blockbench)
 * y empaqueta automáticamente TrajanoPack.zip calculando su SHA-1.
 */
public final class ResourcePackBuilder {

    public record BuildResult(File zipFile, String sha1Hex, int fileCount) {}

    private final TrajanoItemsPlugin plugin;

    public ResourcePackBuilder(TrajanoItemsPlugin plugin) {
        this.plugin = plugin;
    }

    public void ensureDefaultStructure() {
        File packRoot = new File(plugin.getDataFolder(), "resourcepack");
        File texturesDir = new File(packRoot, "assets/trajano/textures/item");
        File modelsDir = new File(packRoot, "assets/trajano/models/item");
        if (!texturesDir.exists()) texturesDir.mkdirs();
        if (!modelsDir.exists()) modelsDir.mkdirs();

        File mcmeta = new File(packRoot, "pack.mcmeta");
        if (!mcmeta.exists()) {
            String json = """
                {
                  "pack": {
                    "pack_format": 55,
                    "supported_formats": [34, 99],
                    "description": "Resource Pack Oficial - Suite Trajano"
                  }
                }
                """;
            try {
                Files.writeString(mcmeta.toPath(), json, StandardCharsets.UTF_8);
            } catch (IOException ignored) {}
        }
    }

    public BuildResult buildZip() throws Exception {
        ensureDefaultStructure();
        File packRoot = new File(plugin.getDataFolder(), "resourcepack");
        File outZip = new File(plugin.getDataFolder(), "TrajanoPack.zip");

        int[] count = {0};
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outZip))) {
            zipRecursive(packRoot, packRoot, zos, count);
        }

        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        try (FileInputStream fis = new FileInputStream(outZip)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) sha1.update(buf, 0, n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : sha1.digest()) hex.append(String.format("%02x", b));

        return new BuildResult(outZip, hex.toString(), count[0]);
    }

    private void zipRecursive(File root, File current, ZipOutputStream zos, int[] count) throws IOException {
        File[] files = current.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                zipRecursive(root, f, zos, count);
            } else {
                String rel = root.toPath().relativize(f.toPath()).toString().replace("\\", "/");
                zos.putNextEntry(new ZipEntry(rel));
                Files.copy(f.toPath(), zos);
                zos.closeEntry();
                count[0]++;
            }
        }
    }
}
