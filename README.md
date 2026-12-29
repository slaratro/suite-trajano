# Suite Trajano (Paper 1.21.8 / Java 21 / Java + Bedrock)

Monorepo modular de plugins propios para el servidor **Trajano**:

- **`trajano-core`**: Utilidades compartidas (MiniMessage/Adventure, `ItemBuilder`, `BedrockForms` para Floodgate/Cumulus, `PlacedBlockTracker` en Chunk PDC anti-exploit).
- **`TrajanoLaburos` (`MisLaburos v2`)**:
  - 10 oficios con niveles independientes (1–50), Nivel Global (1–100) y Prestigio (`/l prestigio`).
  - Cambio rápido: `/l <oficio>`, `/l volver` (alterna al anterior), `/l auto` (`OFF` / `SUGERIR` botón 1-click / `AUTO` cambio automático).
  - Racha/Combo en vivo con BossBar (`x1.10`, `x1.25`, `x1.50`), 3 Contratos Diarios (`/l misiones`) y Pesca Especial (Raro/Épico/Mítico).
  - Persistencia SQLite asíncrona con migración automática de `MisLaburos/trabajos.yml`.
  - Recarga en caliente sin reiniciar: `/l reload`.
- **`TrajanoEnchants`**:
  - Encantamientos personalizados 100% compatibles Java + Bedrock (PDC + Lore + Yunque + Mesa de Encantamientos + Tienda `/enchants`).
  - Incluye: **Deshojador** I–III (Azada LeafCapitator), **Talador** I–III (Hacha TreeCapitator + replantado), **Fundición** I (Pico auto-smelt), **Imán** I (Telekinesis), **Cosechador** I–II (Azada 3x3/5x5 + replantado) y **Veta** I–II (Pico VeinMiner).
  - Recarga en caliente sin reiniciar: `/tenchant reload`.
- **`TrajanoKits` (`MiKit v2`)**:
  - Kits declarativos en `kits.yml` (cooldown semanal por defecto) + creador in-game `/kit crear <nombre> [cooldownSeg]`.
  - Menú y preview centrados, cooldowns persistentes en SQLite, entrega segura y soporte Bedrock.
  - Recarga en caliente sin reiniciar: `/kit reload`.
- **`TrajanoEventos`**:
  - Racha de conexión diaria (7 días, menú centrado `/diario`, Libro Encantado Custom al Día 7).
  - Eventos automáticos globales cada 90 min (o manual `/evento iniciar`): **Fiebre del Oro**, **Torneo de Pesca**, **Suministros Aéreos (Supply Drop)** y **Lluvia de XP x2**.
  - Recarga en caliente sin reiniciar: `/evento reload`.
- **`TrajanoSubastas`** *(reemplaza `PlayerAuctions`)*:
  - Casa de Subastas moderna (`/ah`, `/ah vender <precio>`, `/ah buscar`, `/ah expirados`, `/ah mias`), confirmación de compra, SQLite con serialización completa NBT/PDC, pagos offline y soporte Bedrock.
- **`TrajanoTienda`** *(reemplaza `EconomyShopGUI`)*:
  - Tienda con 7 categorías centradas (`/tienda`), precios dinámicos por oferta/demanda, `/vender mano` y `/vender todo`, YAML recargable en caliente (`/tienda reload`) y soporte Bedrock.
- **`TrajanoMobs`** *(reemplaza `LevelledMobs`)*:
  - Mobs hostiles con niveles por distancia al spawn (Nv. 1–50), Mini-Jefes con botín épico y chance de Libro Encantado Custom, desactivado automáticamente en mundos SkyBlock.
- **`TrajanoGenerador`**:
  - Generadores tradicionales de Cobblestone y Stone (lava + agua) con probabilidades configurables de generar minerales (`COAL_ORE`..`DIAMOND_ORE`/`EMERALD_ORE`/`NETHER_QUARTZ_ORE`) y bloques completos de mineral (`IRON_BLOCK`, `GOLD_BLOCK`, `DIAMOND_BLOCK`, `ANCIENT_DEBRIS`), tablas separadas para Survival y SkyBlock, menú `/generador` y recarga en caliente (`/generador reload`).

## Compilación
```bash
mvn clean package
```
Los 8 JARs finales se generan en:
- `trajano-laburos/target/TrajanoLaburos.jar`
- `trajano-enchants/target/TrajanoEnchants.jar`
- `trajano-kits/target/TrajanoKits.jar`
- `trajano-eventos/target/TrajanoEventos.jar`
- `trajano-subastas/target/TrajanoSubastas.jar`
- `trajano-tienda/target/TrajanoTienda.jar`
- `trajano-mobs/target/TrajanoMobs.jar`
- `trajano-generador/target/TrajanoGenerador.jar`
