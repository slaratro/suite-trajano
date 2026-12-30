package com.slaratro.trajano.util.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.util.TrajanoUtilPlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Construye y entrega la Guía Oficial de Trajano al primer login tras AuthMe.
 */
public final class WelcomeBookService {

    private final TrajanoUtilPlugin plugin;
    private final NamespacedKey receivedKey;
    private final Map<UUID, Long> bookCooldowns = new ConcurrentHashMap<>();

    public WelcomeBookService(TrajanoUtilPlugin plugin) {
        this.plugin = plugin;
        this.receivedKey = new NamespacedKey(plugin, "welcome_book_v1");
    }

    public void handleFirstLogin(Player player) {
        if (player == null || !player.isOnline()) return;
        byte already = player.getPersistentDataContainer()
            .getOrDefault(receivedKey, PersistentDataType.BYTE, (byte) 0);
        if (already == 1) return;

        player.getPersistentDataContainer().set(receivedKey, PersistentDataType.BYTE, (byte) 1);
        ItemStack book = buildGuideBook();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(book);
            for (ItemStack rem : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
            TextUtil.playLevelUp(player);
            TextUtil.send(player, "<gold><bold>📖 ¡Bienvenido a Trajano!</bold></gold> <gray>Recibiste la <yellow>Guía Oficial</yellow> en tu inventario (usa <white>/guia</white> cuando quieras).</gray>");
            player.openBook(book);
        }, 25L);
    }

    public void openBook(Player player) {
        player.openBook(buildGuideBook());
    }

    public void givePhysicalBook(Player player) {
        long now = System.currentTimeMillis();
        long last = bookCooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 30_000L) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Espera unos segundos antes de pedir otra copia física (puedes leerla con <white>/guia</white>).</red>");
            return;
        }
        bookCooldowns.put(player.getUniqueId(), now);
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(buildGuideBook());
        for (ItemStack rem : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rem);
        }
        TextUtil.playOk(player);
        TextUtil.send(player, "<green>¡Recibiste una copia de la <yellow>Guía Oficial de Trajano</yellow>!</green>");
    }

    public ItemStack buildGuideBook() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        if (meta == null) return book;

        meta.title(TextUtil.parse("<gold><bold>Guía de Trajano</bold></gold>"));
        meta.author(TextUtil.parse("<yellow>Servidor Trajano</yellow>"));
        meta.setGeneration(BookMeta.Generation.ORIGINAL);

        List<Component> pages = List.of(
            // Página 1: Portada
            TextUtil.parse(
                "<gold><bold>  ✦ TRAJANO ✦</bold></gold>\n"
                + "<dark_gray>━━━━━━━━━━━━━━━━</dark_gray>\n\n"
                + "<black>¡Bienvenido al servidor <dark_green><bold>Survival + SkyBlock</bold></dark_green>!\n\n"
                + "En este libro tienes todos los comandos y sistemas propios de la <dark_purple><bold>Suite Trajano</bold></dark_purple>.\n\n"
                + "<dark_gray>Puedes reabrir esta guía en cualquier momento con:\n"
                + "<blue><bold>/guia</bold></blue></dark_gray>"
            ),
            // Página 2: Trabajos y Niveles
            TextUtil.parse(
                "<dark_green><bold>⚒ TRABAJOS</bold></dark_green>\n"
                + "<dark_gray>━━━━━━━━━━━━━━━━</dark_gray>\n"
                + "<blue>/l</blue> <black>Abre la Oficina de Empleo (10 oficios).\n"
                + "<blue>/l <oficio></blue> <black>Cambia al instante.\n"
                + "<blue>/l volver</blue> <black>Alterna al trabajo anterior.\n"
                + "<blue>/l auto</blue> <black>Modo cambio automático o sugerencia 1-click.\n"
                + "<blue>/l misiones</blue> <black>3 contratos diarios.\n"
                + "<blue>/l prestigio</blue> <black>Asciende en Nv.50 (+15% ganancias)."
            ),
            // Página 3: Tienda, Venta y Subastas
            TextUtil.parse(
                "<dark_aqua><bold>💰 ECONOMÍA</bold></dark_aqua>\n"
                + "<dark_gray>━━━━━━━━━━━━━━━━</dark_gray>\n"
                + "<blue>/tienda</blue> <black>Catálogo completo (14 categorías y precios dinámicos).\n"
                + "<blue>/tienda buscar <txt></blue> <black>Busca cualquier ítem.\n"
                + "<blue>/vender</blue> <black>Abre un cofre: deposita y al cerrar se vende todo!\n"
                + "<blue>/vender mano|todo</blue> <black>Venta rápida.\n"
                + "<blue>/ah</blue> <black>Casa de Subastas entre jugadores (<blue>/ah vender <precio></blue>)."
            ),
            // Página 4: Encantamientos Custom
            TextUtil.parse(
                "<dark_purple><bold>✨ ENCANTAMIENTOS</bold></dark_purple>\n"
                + "<dark_gray>━━━━━━━━━━━━━━━━</dark_gray>\n"
                + "<blue>/enchants</blue> <black>Tienda de libros exclusivos:\n"
                + "• <dark_green>Deshojador</dark_green> (Azada): saca hojas + Manzanas Doradas.\n"
                + "• <gold>Talador</gold> (Hacha): tala árboles.\n"
                + "• <dark_red>Fundición</dark_red> (Pico): auto-cocina.\n"
                + "• <blue>Imán</blue>: drops al inventario.\n"
                + "• <dark_green>Cosechador</dark_green> y <dark_purple>Veta</dark_purple>.\n"
                + "<dark_gray>Tip: Mantén SHIFT para pausar.</dark_gray>"
            ),
            // Página 5: SkyBlock y Generador
            TextUtil.parse(
                "<blue><bold>🏝 SKYBLOCK & GEN</bold></blue>\n"
                + "<dark_gray>━━━━━━━━━━━━━━━━</dark_gray>\n"
                + "<blue>/is</blue> <black>Crea o viaja a tu isla SkyBlock (inventario separado de Survival!).\n"
                + "<blue>/is team invite <nick></blue> <black>Invita amigos a tu isla (hasta 4).\n"
                + "<blue>/spawn</blue> <black>Vuelve al Survival.\n\n"
                + "<blue>/generador</blue> <black>Mira las chances de que Lava+Agua generen minerales y bloques de oro/diamante!"
            ),
            // Página 6: Kits, Racha Diaria y Eventos
            TextUtil.parse(
                "<gold><bold>🎁 KITS Y EVENTOS</bold></gold>\n"
                + "<dark_gray>━━━━━━━━━━━━━━━━</dark_gray>\n"
                + "<blue>/kit</blue> <black>Kits semanales (Click Der = Preview).\n"
                + "<blue>/diario</blue> <black>Racha de 7 días con premio épico y Libro Custom al Día 7.\n"
                + "<blue>/evento</blue> <black>Eventos globales cada 90 min: Fiebre del Oro, Torneo de Pesca, Cofre Aéreo y Lluvia de XP!"
            ),
            // Página 7: RPG, Mobs y Utilidades
            TextUtil.parse(
                "<dark_red><bold>⚔ MOBS Y SKILLS</bold></dark_red>\n"
                + "<dark_gray>━━━━━━━━━━━━━━━━</dark_gray>\n"
                + "<black>Al alejarte del spawn los mobs suben de nivel y pueden aparecer <dark_red><bold>Mini-Jefes</bold></dark_red> con botín épico.\n\n"
                + "<blue>/skills</blue> <black>Habilidades RPG y atributos (AuraSkills).\n"
                + "<blue>/sit</blue> <black>Siéntate en cualquier bloque (o Click Der en escaleras/losas!).\n"
                + "<blue>/sb</blue> <black>Oculta o muestra el Scoreboard."
            ),
            // Página 8: Comandos Clásicos y Voz
            TextUtil.parse(
                "<dark_blue><bold>🌍 EXTRAS ÚTILES</bold></dark_blue>\n"
                + "<dark_gray>━━━━━━━━━━━━━━━━</dark_gray>\n"
                + "<blue>/sethome</blue> & <blue>/home</blue> <black>Guarda tu casa.\n"
                + "<blue>/tpa <nick></blue> <black>Pide teletransporte a un amigo.\n"
                + "<blue>/msg <nick></blue> <black>Mensaje privado.\n"
                + "<blue>/skin <nick></blue> <black>Cambia tu skin.\n\n"
                + "<dark_green><bold>🎙 Chat de Voz:</bold></dark_green> <black>Si usas Simple Voice Chat, pulsa <bold>V</bold> para configurar tu micrófono.\n"
                + "<dark_gray>¡A disfrutar Trajano!</dark_gray>"
            )
        );

        meta.pages(pages);
        book.setItemMeta(meta);
        return book;
    }
}
