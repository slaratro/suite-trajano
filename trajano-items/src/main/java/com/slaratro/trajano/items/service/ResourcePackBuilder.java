package com.slaratro.trajano.items.service;

import com.slaratro.trajano.items.TrajanoItemsPlugin;
import com.slaratro.trajano.items.model.CustomItemDef;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Extrae las texturas, modelos 26.3 y armaduras custom incluidos en el JAR hacia
 * plugins/TrajanoItems/resourcepack/ (sin sobrescribir ediciones manuales del admin)
 * y compila automáticamente TrajanoPack.zip calculando su SHA-1 determinista.
 */
public final class ResourcePackBuilder {

    public record BuildResult(File zipFile, String sha1Hex, int fileCount) {}

    private final TrajanoItemsPlugin plugin;
    private volatile String lastSha1 = "";

    public ResourcePackBuilder(TrajanoItemsPlugin plugin) {
        this.plugin = plugin;
    }

    public String getLastSha1() {
        return lastSha1;
    }

    public void ensureDefaultStructure() {
        File packRoot = new File(plugin.getDataFolder(), "resourcepack");
        if (!packRoot.exists()) packRoot.mkdirs();

        // Actualizar pack.mcmeta legacy si contiene el campo obsoleto supported_formats (incompatible en 26.3)
        File mcmeta = new File(packRoot, "pack.mcmeta");
        boolean forceMcmeta = false;
        if (mcmeta.exists()) {
            try {
                String existing = Files.readString(mcmeta.toPath(), StandardCharsets.UTF_8);
                if (existing.contains("supported_formats") || !existing.contains("min_format")) {
                    forceMcmeta = true;
                }
            } catch (IOException ignored) {}
        }

        extractBundled("resourcepack/pack.mcmeta", forceMcmeta);
        extractBundled("resourcepack/pack.png", false);

        for (CustomItemDef def : CustomItemDef.values()) {
            String id = def.getId();
            extractBundled("resourcepack/assets/trajano/items/" + id + ".json", false);
            extractBundled("resourcepack/assets/trajano/models/item/" + id + ".json", false);
            extractBundled("resourcepack/assets/trajano/textures/item/" + id + ".png", false);
        }

        for (String equip : List.of("viento", "minero")) {
            extractBundled("resourcepack/assets/trajano/equipment/" + equip + ".json", false);
            extractBundled("resourcepack/assets/trajano/textures/entity/equipment/humanoid/" + equip + ".png", false);
        }
    }

    private void extractBundled(String resourcePath, boolean overwrite) {
        File outFile = new File(plugin.getDataFolder(), resourcePath);
        if (outFile.exists() && !overwrite) return;
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        try (InputStream in = plugin.getResource(resourcePath)) {
            if (in == null) {
                plugin.getLogger().warning("Recurso interno no encontrado en JAR: " + resourcePath);
                return;
            }
            Files.copy(in, outFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo extraer " + resourcePath + ": " + e.getMessage());
        }
    }

    public BuildResult buildZip() throws Exception {
        ensureDefaultStructure();
        File packRoot = new File(plugin.getDataFolder(), "resourcepack");
        File outZip = new File(plugin.getDataFolder(), "TrajanoPack.zip");
        File tmpZip = new File(plugin.getDataFolder(), "TrajanoPack.zip.tmp");

        List<File> files = new ArrayList<>();
        collectFiles(packRoot, files);
        files.sort(Comparator.comparing(f -> packRoot.toPath().relativize(f.toPath()).toString().replace("\\", "/")));

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tmpZip))) {
            for (File f : files) {
                String rel = packRoot.toPath().relativize(f.toPath()).toString().replace("\\", "/");
                ZipEntry entry = new ZipEntry(rel);
                entry.setTime(0L);
                zos.putNextEntry(entry);
                Files.copy(f.toPath(), zos);
                zos.closeEntry();
            }
        }
        Files.move(tmpZip.toPath(), outZip.toPath(), StandardCopyOption.REPLACE_EXISTING);

        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        try (FileInputStream fis = new FileInputStream(outZip)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) sha1.update(buf, 0, n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : sha1.digest()) hex.append(String.format("%02x", b));
        this.lastSha1 = hex.toString();

        return new BuildResult(outZip, this.lastSha1, files.size());
    }

    private void collectFiles(File current, List<File> out) {
        File[] list = current.listFiles();
        if (list == null) return;
        Arrays.sort(list, Comparator.comparing(File::getName));
        for (File f : list) {
            if (f.isDirectory()) {
                collectFiles(f, out);
            } else {
                out.add(f);
            }
        }
    }
}
