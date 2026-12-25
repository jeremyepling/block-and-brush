# Blocks excluded from the Block & Brush palette

On vanilla Minecraft 26.3 with Block & Brush 0.0.69 for Fabric, [498 block IDs are unavailable as palette materials](#unavailable-as-palette-materials) and [112 more are usable from the offhand](#usable-from-the-offhand) but absent from the picker. The picker includes 676 of the 1,286 vanilla block IDs.

Each vanilla ID is listed once under an applicable reason. Some blocks meet more than one exclusion rule. The `minecraft:` prefix is omitted throughout.

The list checks block IDs. Certain individual states of otherwise eligible blocks are also excluded, including waterlogged states, double slabs, multiple candles in one cell, stacked snow layers and nonpersistent leaves. The picker offers persistent leaves.

The **All** view with **Show shapes** enabled and **Inventory** disabled shows the broadest picker list. The opening server preview uses a smaller color catalog. The Paintbrush editor ranks visible faces from the picker for the starting shape, subject to stock and palette settings.

## Unavailable as palette materials

### Blocks with extra stored data (183)

Block & Brush history records block states and item costs. Restoring inventories, sign text, banner patterns and other block-entity data would require tracking that extra data.

`acacia_hanging_sign`, `acacia_shelf`, `acacia_sign`, `acacia_wall_hanging_sign`, `acacia_wall_sign`,
`bamboo_hanging_sign`, `bamboo_shelf`, `bamboo_sign`, `bamboo_wall_hanging_sign`, `bamboo_wall_sign`,
`barrel`, `beacon`, `bee_nest`, `beehive`, `bell`, `birch_hanging_sign`, `birch_shelf`, `birch_sign`,
`birch_wall_hanging_sign`, `birch_wall_sign`, `black_banner`, `black_shulker_box`, `black_wall_banner`,
`blast_furnace`, `blue_banner`, `blue_shulker_box`, `blue_wall_banner`, `brewing_stand`, `brown_banner`,
`brown_shulker_box`, `brown_wall_banner`, `calibrated_sculk_sensor`, `campfire`, `cherry_hanging_sign`,
`cherry_shelf`, `cherry_sign`, `cherry_wall_hanging_sign`, `cherry_wall_sign`, `chest`, `chiseled_bookshelf`,
`comparator`, `copper_chest`, `copper_golem_statue`, `crafter`, `creaking_heart`, `creeper_head`,
`creeper_wall_head`, `crimson_hanging_sign`, `crimson_shelf`, `crimson_sign`, `crimson_wall_hanging_sign`,
`crimson_wall_sign`, `cyan_banner`, `cyan_shulker_box`, `cyan_wall_banner`, `dark_oak_hanging_sign`,
`dark_oak_shelf`, `dark_oak_sign`, `dark_oak_wall_hanging_sign`, `dark_oak_wall_sign`, `daylight_detector`,
`decorated_pot`, `dispenser`, `dragon_head`, `dragon_wall_head`, `dropper`, `enchanting_table`, `end_gateway`,
`end_portal`, `ender_chest`, `exposed_copper_chest`, `exposed_copper_golem_statue`, `furnace`, `gray_banner`,
`gray_shulker_box`, `gray_wall_banner`, `green_banner`, `green_shulker_box`, `green_wall_banner`, `hopper`,
`jukebox`, `jungle_hanging_sign`, `jungle_shelf`, `jungle_sign`, `jungle_wall_hanging_sign`,
`jungle_wall_sign`, `lectern`, `light_blue_banner`, `light_blue_shulker_box`, `light_blue_wall_banner`,
`light_gray_banner`, `light_gray_shulker_box`, `light_gray_wall_banner`, `lime_banner`, `lime_shulker_box`,
`lime_wall_banner`, `magenta_banner`, `magenta_shulker_box`, `magenta_wall_banner`, `mangrove_hanging_sign`,
`mangrove_shelf`, `mangrove_sign`, `mangrove_wall_hanging_sign`, `mangrove_wall_sign`, `moving_piston`,
`oak_hanging_sign`, `oak_shelf`, `oak_sign`, `oak_wall_hanging_sign`, `oak_wall_sign`, `orange_banner`,
`orange_shulker_box`, `orange_wall_banner`, `oxidized_copper_chest`, `oxidized_copper_golem_statue`,
`pale_oak_hanging_sign`, `pale_oak_shelf`, `pale_oak_sign`, `pale_oak_wall_hanging_sign`,
`pale_oak_wall_sign`, `piglin_head`, `piglin_wall_head`, `pink_banner`, `pink_shulker_box`,
`pink_wall_banner`, `player_head`, `player_wall_head`, `poplar_hanging_sign`, `poplar_shelf`, `poplar_sign`,
`poplar_wall_hanging_sign`, `poplar_wall_sign`, `potent_sulfur`, `purple_banner`, `purple_shulker_box`,
`purple_wall_banner`, `red_banner`, `red_shulker_box`, `red_wall_banner`, `sculk_catalyst`, `sculk_sensor`,
`sculk_shrieker`, `shulker_box`, `skeleton_skull`, `skeleton_wall_skull`, `smoker`, `soul_campfire`,
`spawner`, `spruce_hanging_sign`, `spruce_shelf`, `spruce_sign`, `spruce_wall_hanging_sign`,
`spruce_wall_sign`, `suspicious_gravel`, `suspicious_sand`, `trapped_chest`, `trial_spawner`, `vault`,
`warped_hanging_sign`, `warped_shelf`, `warped_sign`, `warped_wall_hanging_sign`, `warped_wall_sign`,
`waxed_copper_chest`, `waxed_copper_golem_statue`, `waxed_exposed_copper_chest`,
`waxed_exposed_copper_golem_statue`, `waxed_oxidized_copper_chest`, `waxed_oxidized_copper_golem_statue`,
`waxed_weathered_copper_chest`, `waxed_weathered_copper_golem_statue`, `weathered_copper_chest`,
`weathered_copper_golem_statue`, `white_banner`, `white_shulker_box`, `white_wall_banner`,
`wither_skeleton_skull`, `wither_skeleton_wall_skull`, `yellow_banner`, `yellow_shulker_box`,
`yellow_wall_banner`, `zombie_head`, `zombie_wall_head`

### Blocks without a matching placeable item (86)

Block & Brush requires a block item for the same block and the same registry ID so it can spend or refund the block. This excludes crops placed from seeds, wall versions that share the standing item, filled cauldrons and potted plants.

`attached_melon_stem`, `attached_pumpkin_stem`, `bamboo_sapling`, `beetroots`, `big_dripleaf_stem`,
`black_candle_cake`, `blue_candle_cake`, `brown_candle_cake`, `candle_cake`, `carrots`, `cave_vines`,
`cave_vines_plant`, `cocoa`, `copper_wall_torch`, `cyan_candle_cake`, `fire`, `frosted_ice`,
`gray_candle_cake`, `green_candle_cake`, `lava_cauldron`, `light_blue_candle_cake`, `light_gray_candle_cake`,
`lime_candle_cake`, `magenta_candle_cake`, `melon_stem`, `orange_candle_cake`, `pink_candle_cake`,
`piston_head`, `pitcher_crop`, `potatoes`, `potted_acacia_sapling`, `potted_allium`, `potted_azalea_bush`,
`potted_azure_bluet`, `potted_bamboo`, `potted_birch_sapling`, `potted_blue_orchid`, `potted_brown_mushroom`,
`potted_cactus`, `potted_cherry_sapling`, `potted_closed_eyeblossom`, `potted_cornflower`,
`potted_crimson_fungus`, `potted_crimson_roots`, `potted_dandelion`, `potted_dark_oak_sapling`,
`potted_dead_bush`, `potted_fern`, `potted_flowering_azalea_bush`, `potted_golden_dandelion`,
`potted_jungle_sapling`, `potted_lily_of_the_valley`, `potted_mangrove_propagule`, `potted_oak_sapling`,
`potted_open_eyeblossom`, `potted_orange_tulip`, `potted_oxeye_daisy`, `potted_pale_oak_sapling`,
`potted_pink_tulip`, `potted_poplar_sapling`, `potted_poppy`, `potted_red_mushroom`, `potted_red_tulip`,
`potted_spruce_sapling`, `potted_torchflower`, `potted_warped_fungus`, `potted_warped_roots`,
`potted_white_tulip`, `potted_wither_rose`, `powder_snow`, `powder_snow_cauldron`, `pumpkin_stem`,
`purple_candle_cake`, `red_candle_cake`, `soul_fire`, `soul_wall_torch`, `sweet_berry_bush`,
`torchflower_crop`, `tripwire`, `twisting_vines_plant`, `wall_torch`, `water_cauldron`, `weeping_vines_plant`,
`wheat`, `white_candle_cake`, `yellow_candle_cake`

### Blocks with unsupported state properties (105)

The state filter accepts a limited set of properties on ordinary blocks, with specific exceptions. Doors and beds have linked halves. Other entries have properties such as growth, rail shape, power, bites, moisture or face attachments.

`acacia_door`, `acacia_sapling`, `activator_rail`, `bamboo`, `bamboo_door`, `big_dripleaf`, `birch_door`,
`birch_sapling`, `black_bed`, `blue_bed`, `brown_bed`, `brown_mushroom_block`, `cactus`, `cake`,
`cherry_door`, `cherry_sapling`, `chorus_flower`, `chorus_plant`, `composter`, `copper_bulb`, `copper_door`,
`crimson_door`, `cyan_bed`, `dark_oak_door`, `dark_oak_sapling`, `dried_ghast`, `exposed_copper_bulb`,
`exposed_copper_door`, `farmland`, `glow_lichen`, `gray_bed`, `green_bed`, `grindstone`, `iron_door`,
`jungle_door`, `jungle_sapling`, `large_fern`, `leaf_litter`, `light_blue_bed`, `light_gray_bed`, `lilac`,
`lime_bed`, `magenta_bed`, `mangrove_door`, `mangrove_propagule`, `mushroom_stem`, `nether_wart`,
`note_block`, `oak_door`, `oak_sapling`, `orange_bed`, `oxidized_copper_bulb`, `oxidized_copper_door`,
`pale_hanging_moss`, `pale_moss_carpet`, `pale_oak_door`, `pale_oak_sapling`, `peony`, `pink_bed`,
`pink_petals`, `piston`, `pitcher_plant`, `pointed_dripstone`, `poplar_door`, `poplar_sapling`,
`powered_rail`, `purple_bed`, `rail`, `red_bed`, `red_mushroom_block`, `redstone_lamp`, `resin_clump`,
`respawn_anchor`, `rose_bush`, `scaffolding`, `sculk_vein`, `shelf_mushroom`, `small_dripleaf`, `sniffer_egg`,
`spruce_door`, `spruce_sapling`, `sticky_piston`, `straw_bed`, `sugar_cane`, `sulfur_spike`, `sunflower`,
`tall_grass`, `turtle_egg`, `twisting_vines`, `vine`, `warped_door`, `waxed_copper_bulb`, `waxed_copper_door`,
`waxed_exposed_copper_bulb`, `waxed_exposed_copper_door`, `waxed_oxidized_copper_bulb`,
`waxed_oxidized_copper_door`, `waxed_weathered_copper_bulb`, `waxed_weathered_copper_door`,
`weathered_copper_bulb`, `weathered_copper_door`, `weeping_vines`, `white_bed`, `wildflowers`, `yellow_bed`

### Redstone signal sources (50)

Block & Brush excludes blocks whose default state is marked as a signal source. Comparators, trapped chests and several sensors also have block entities and appear in that group.

`acacia_button`, `acacia_pressure_plate`, `bamboo_button`, `bamboo_pressure_plate`, `birch_button`,
`birch_pressure_plate`, `cherry_button`, `cherry_pressure_plate`, `crimson_button`, `crimson_pressure_plate`,
`dark_oak_button`, `dark_oak_pressure_plate`, `detector_rail`, `exposed_lightning_rod`,
`heavy_weighted_pressure_plate`, `jungle_button`, `jungle_pressure_plate`, `lever`,
`light_weighted_pressure_plate`, `lightning_rod`, `mangrove_button`, `mangrove_pressure_plate`, `oak_button`,
`oak_pressure_plate`, `observer`, `oxidized_lightning_rod`, `pale_oak_button`, `pale_oak_pressure_plate`,
`polished_blackstone_button`, `polished_blackstone_pressure_plate`, `poplar_button`, `poplar_pressure_plate`,
`redstone_block`, `redstone_torch`, `redstone_wall_torch`, `redstone_wire`, `repeater`, `spruce_button`,
`spruce_pressure_plate`, `stone_button`, `stone_pressure_plate`, `target`, `tripwire_hook`, `warped_button`,
`warped_pressure_plate`, `waxed_exposed_lightning_rod`, `waxed_lightning_rod`, `waxed_oxidized_lightning_rod`,
`waxed_weathered_lightning_rod`, `weathered_lightning_rod`

### Blocks with fluid in their default state (39)

Block & Brush excludes default states that contain fluid. This includes water and lava themselves, water plants, and some decorations that are waterlogged by default.

`brain_coral`, `brain_coral_fan`, `brain_coral_wall_fan`, `bubble_column`, `bubble_coral`, `bubble_coral_fan`,
`bubble_coral_wall_fan`, `conduit`, `dead_brain_coral`, `dead_brain_coral_fan`, `dead_brain_coral_wall_fan`,
`dead_bubble_coral`, `dead_bubble_coral_fan`, `dead_bubble_coral_wall_fan`, `dead_fire_coral`,
`dead_fire_coral_fan`, `dead_fire_coral_wall_fan`, `dead_horn_coral`, `dead_horn_coral_fan`,
`dead_horn_coral_wall_fan`, `dead_tube_coral`, `dead_tube_coral_fan`, `dead_tube_coral_wall_fan`,
`fire_coral`, `fire_coral_fan`, `fire_coral_wall_fan`, `horn_coral`, `horn_coral_fan`, `horn_coral_wall_fan`,
`kelp`, `kelp_plant`, `lava`, `sea_pickle`, `seagrass`, `tall_seagrass`, `tube_coral`, `tube_coral_fan`,
`tube_coral_wall_fan`, `water`

### Operator and structure-control blocks (8)

Block & Brush excludes game-master blocks and items and explicitly excludes structure void.

`chain_command_block`, `command_block`, `jigsaw`, `repeating_command_block`, `structure_block`,
`structure_void`, `test_block`, `test_instance_block`

### Unbreakable and special world blocks (5)

Block & Brush rejects blocks with negative destroy speed. This group includes barrier and light, which are also restricted Minecraft tools.

`barrier`, `bedrock`, `end_portal_frame`, `light`, `nether_portal`

### Infested blocks (7)

Infested blocks can release silverfish when broken.

`infested_chiseled_stone_bricks`, `infested_cobblestone`, `infested_cracked_stone_bricks`,
`infested_deepslate`, `infested_mossy_stone_bricks`, `infested_stone`, `infested_stone_bricks`

### Living coral blocks (5)

Living coral blocks can die and change into a different block when dry. The dead full-block versions are eligible for the picker.

`brain_coral_block`, `bubble_coral_block`, `fire_coral_block`, `horn_coral_block`, `tube_coral_block`

### Carved pumpkins and jack o’lanterns (2)

These blocks can trigger golem construction and consume neighboring blocks.

`carved_pumpkin`, `jack_o_lantern`

### Sponges (2)

Sponge absorbs nearby water. Wet sponge can dry and change into sponge.

`sponge`, `wet_sponge`

### Regular ice (1)

Regular ice can melt into water. Packed ice and blue ice are eligible for the picker.

`ice`

### Budding amethyst (1)

Block & Brush explicitly excludes the block that grows amethyst buds in adjacent cells.

`budding_amethyst`

### TNT (1)

TNT can prime into an explosive entity.

`tnt`

### Empty space (3)

The edit engine represents these as air. They cannot be material swatches.

`air`, `cave_air`, `void_air`

## Usable from the offhand

The picker shows full collision blocks, supported shapes, leaves, dirt path, mud and soul sand. The blocks below passed swatch validation and can supply the starting material from the offhand. Placement still depends on the target and any required support.

`allium`, `amethyst_cluster`, `anvil`, `azalea`, `azure_bluet`, `black_candle`, `black_carpet`, `blue_candle`,
`blue_carpet`, `blue_orchid`, `brown_candle`, `brown_carpet`, `brown_mushroom`, `bush`, `cactus_flower`,
`candle`, `cauldron`, `chipped_anvil`, `closed_eyeblossom`, `cobweb`, `copper_chain`, `copper_lantern`,
`copper_torch`, `cornflower`, `crimson_fungus`, `crimson_roots`, `cyan_candle`, `cyan_carpet`,
`damaged_anvil`, `dandelion`, `dead_bush`, `dragon_egg`, `end_rod`, `exposed_copper_chain`,
`exposed_copper_lantern`, `fern`, `firefly_bush`, `flower_pot`, `flowering_azalea`, `frogspawn`,
`golden_dandelion`, `gray_candle`, `gray_carpet`, `green_candle`, `green_carpet`, `hanging_roots`,
`heavy_core`, `honey_block`, `iron_chain`, `ladder`, `lantern`, `large_amethyst_bud`, `light_blue_candle`,
`light_blue_carpet`, `light_gray_candle`, `light_gray_carpet`, `lily_of_the_valley`, `lily_pad`,
`lime_candle`, `lime_carpet`, `magenta_candle`, `magenta_carpet`, `medium_amethyst_bud`, `moss_carpet`,
`nether_sprouts`, `open_eyeblossom`, `orange_candle`, `orange_carpet`, `orange_tulip`, `oxeye_daisy`,
`oxidized_copper_chain`, `oxidized_copper_lantern`, `pink_candle`, `pink_carpet`, `pink_tulip`, `poppy`,
`purple_candle`, `purple_carpet`, `red_candle`, `red_carpet`, `red_mushroom`, `red_shrub`, `red_tulip`,
`short_dry_grass`, `short_grass`, `small_amethyst_bud`, `snow`, `soul_lantern`, `soul_torch`, `spore_blossom`,
`stonecutter`, `tall_dry_grass`, `torch`, `torchflower`, `warped_fungus`, `warped_roots`,
`waxed_copper_chain`, `waxed_copper_lantern`, `waxed_exposed_copper_chain`, `waxed_exposed_copper_lantern`,
`waxed_oxidized_copper_chain`, `waxed_oxidized_copper_lantern`, `waxed_weathered_copper_chain`,
`waxed_weathered_copper_lantern`, `weathered_copper_chain`, `weathered_copper_lantern`, `white_candle`,
`white_carpet`, `white_tulip`, `wither_rose`, `yellow_candle`, `yellow_carpet`

The counts come from loading the vanilla block registry and querying the Block & Brush picker catalog and swatch validator. The source rules are in [WorkshopStates.java](https://github.com/jeremyepling/block-and-brush/blob/1caeb74/src/main/java/net/j40climb/mallet/WorkshopStates.java#L27-L123).
