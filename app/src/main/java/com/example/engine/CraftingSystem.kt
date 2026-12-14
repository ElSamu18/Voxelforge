package com.example.engine

data class RecipeIngredient(
  val item: BlockType,
  val count: Int,
)

data class CraftingRecipe(
  val id: String,
  val output: BlockType,
  val outputCount: Int,
  val ingredients: List<RecipeIngredient>,
  val station: String = "Crafteo",
)

data class TradeOffer(
  val id: String,
  val costItem: BlockType,
  val costCount: Int,
  val rewardItem: BlockType,
  val rewardCount: Int,
  val label: String,
)

data class EnchantmentOption(
  val id: String,
  val name: String,
  val description: String,
  val xpCost: Int,
  val bonusDamage: Int = 0,
  val bonusMiningSpeed: Float = 0f,
  val bonusProtection: Int = 0,
)

object CraftingSystem {
  val recipes: List<CraftingRecipe> = listOf(
    CraftingRecipe("planks", BlockType.PLANKS, 4, listOf(RecipeIngredient(BlockType.WOOD_LOG, 1))),
    CraftingRecipe("sticks", BlockType.STICK, 4, listOf(RecipeIngredient(BlockType.PLANKS, 2))),
    CraftingRecipe("table", BlockType.CRAFTING_TABLE, 1, listOf(RecipeIngredient(BlockType.PLANKS, 4))),
    CraftingRecipe("furnace", BlockType.FURNACE, 1, listOf(RecipeIngredient(BlockType.COBBLESTONE, 8))),
    CraftingRecipe("chest", BlockType.CHEST, 1, listOf(RecipeIngredient(BlockType.PLANKS, 8))),
    CraftingRecipe("torch", BlockType.TORCH, 4, listOf(RecipeIngredient(BlockType.COAL, 1), RecipeIngredient(BlockType.STICK, 1))),
    CraftingRecipe("wood_pick", BlockType.WOOD_PICKAXE, 1, listOf(RecipeIngredient(BlockType.PLANKS, 3), RecipeIngredient(BlockType.STICK, 2))),
    CraftingRecipe("stone_pick", BlockType.STONE_PICKAXE, 1, listOf(RecipeIngredient(BlockType.COBBLESTONE, 3), RecipeIngredient(BlockType.STICK, 2))),
    CraftingRecipe("iron_pick", BlockType.IRON_PICKAXE, 1, listOf(RecipeIngredient(BlockType.IRON_INGOT, 3), RecipeIngredient(BlockType.STICK, 2))),
    CraftingRecipe("diamond_pick", BlockType.DIAMOND_PICKAXE, 1, listOf(RecipeIngredient(BlockType.DIAMOND, 3), RecipeIngredient(BlockType.STICK, 2))),
    CraftingRecipe("iron_sword", BlockType.IRON_SWORD, 1, listOf(RecipeIngredient(BlockType.IRON_INGOT, 2), RecipeIngredient(BlockType.STICK, 1))),
    CraftingRecipe("diamond_sword", BlockType.DIAMOND_SWORD, 1, listOf(RecipeIngredient(BlockType.DIAMOND, 2), RecipeIngredient(BlockType.STICK, 1))),
    CraftingRecipe("bow", BlockType.BOW, 1, listOf(RecipeIngredient(BlockType.STICK, 3), RecipeIngredient(BlockType.WHEAT, 2))),
    CraftingRecipe("arrows", BlockType.ARROW, 6, listOf(RecipeIngredient(BlockType.STICK, 2), RecipeIngredient(BlockType.IRON_INGOT, 1))),
    CraftingRecipe("shield", BlockType.SHIELD, 1, listOf(RecipeIngredient(BlockType.PLANKS, 4), RecipeIngredient(BlockType.IRON_INGOT, 2))),
    CraftingRecipe("iron_armor", BlockType.IRON_ARMOR, 1, listOf(RecipeIngredient(BlockType.IRON_INGOT, 6))),
    CraftingRecipe("diamond_armor", BlockType.DIAMOND_ARMOR, 1, listOf(RecipeIngredient(BlockType.DIAMOND, 6))),
    CraftingRecipe("bread", BlockType.BREAD, 1, listOf(RecipeIngredient(BlockType.WHEAT, 3))),
    // Automation & Rails
    CraftingRecipe("energy_wire", BlockType.ENERGY_WIRE, 4, listOf(RecipeIngredient(BlockType.COAL, 1), RecipeIngredient(BlockType.IRON_INGOT, 1)), "Circuitos"),
    CraftingRecipe("lever", BlockType.LEVER, 1, listOf(RecipeIngredient(BlockType.COBBLESTONE, 1), RecipeIngredient(BlockType.STICK, 1)), "Circuitos"),
    CraftingRecipe("plate", BlockType.PRESSURE_PLATE, 1, listOf(RecipeIngredient(BlockType.STONE, 2)), "Circuitos"),
    CraftingRecipe("energy_torch", BlockType.ENERGY_TORCH, 2, listOf(RecipeIngredient(BlockType.ENERGY_WIRE, 1), RecipeIngredient(BlockType.STICK, 1)), "Circuitos"),
    CraftingRecipe("piston", BlockType.PISTON, 1, listOf(RecipeIngredient(BlockType.PLANKS, 3), RecipeIngredient(BlockType.COBBLESTONE, 4), RecipeIngredient(BlockType.IRON_INGOT, 1)), "Circuitos"),
    CraftingRecipe("dispenser", BlockType.DISPENSER, 1, listOf(RecipeIngredient(BlockType.COBBLESTONE, 6), RecipeIngredient(BlockType.BOW, 1)), "Circuitos"),
    CraftingRecipe("observer", BlockType.OBSERVER, 1, listOf(RecipeIngredient(BlockType.COBBLESTONE, 4), RecipeIngredient(BlockType.ENERGY_WIRE, 2)), "Circuitos"),
    CraftingRecipe("hopper", BlockType.HOPPER, 1, listOf(RecipeIngredient(BlockType.IRON_INGOT, 4), RecipeIngredient(BlockType.CHEST, 1)), "Circuitos"),
    CraftingRecipe("lamp", BlockType.REDSTONE_LAMP, 1, listOf(RecipeIngredient(BlockType.GLOWSTONE, 1), RecipeIngredient(BlockType.ENERGY_WIRE, 2)), "Circuitos"),
    CraftingRecipe("tnt", BlockType.TNT, 1, listOf(RecipeIngredient(BlockType.SAND, 4), RecipeIngredient(BlockType.COAL, 3)), "Circuitos"),
    CraftingRecipe("rail", BlockType.RAIL, 8, listOf(RecipeIngredient(BlockType.IRON_INGOT, 3), RecipeIngredient(BlockType.STICK, 1)), "Transporte"),
    CraftingRecipe("powered_rail", BlockType.POWERED_RAIL, 4, listOf(RecipeIngredient(BlockType.GOLD_INGOT, 2), RecipeIngredient(BlockType.ENERGY_WIRE, 1)), "Transporte"),
    CraftingRecipe("minecart", BlockType.MINECART_ITEM, 1, listOf(RecipeIngredient(BlockType.IRON_INGOT, 5)), "Transporte"),
    // Stations & Smelting/Brewing
    CraftingRecipe("smelt_iron", BlockType.IRON_INGOT, 1, listOf(RecipeIngredient(BlockType.IRON_ORE, 1)), "Horno"),
    CraftingRecipe("smelt_gold", BlockType.GOLD_INGOT, 1, listOf(RecipeIngredient(BlockType.GOLD_ORE, 1)), "Horno"),
    CraftingRecipe("smelt_glass", BlockType.GLASS, 1, listOf(RecipeIngredient(BlockType.SAND, 1)), "Horno"),
    CraftingRecipe("smelt_bricks", BlockType.BRICKS, 1, listOf(RecipeIngredient(BlockType.DIRT, 2)), "Horno"),
    CraftingRecipe("cook_meat", BlockType.COOKED_MEAT, 1, listOf(RecipeIngredient(BlockType.COAL, 1), RecipeIngredient(BlockType.WHEAT, 1)), "Horno"),
    CraftingRecipe("enchant_table", BlockType.ENCHANT_TABLE, 1, listOf(RecipeIngredient(BlockType.OBSIDIAN, 4), RecipeIngredient(BlockType.DIAMOND, 2)), "Magia"),
    CraftingRecipe("brewing_stand", BlockType.BREWING_STAND, 1, listOf(RecipeIngredient(BlockType.COBBLESTONE, 3), RecipeIngredient(BlockType.IRON_INGOT, 1)), "Alquimia"),
    CraftingRecipe("potion_heal", BlockType.POTION_HEAL, 1, listOf(RecipeIngredient(BlockType.GLASS, 1), RecipeIngredient(BlockType.EMERALD, 1)), "Alquimia"),
    CraftingRecipe("potion_speed", BlockType.POTION_SPEED, 1, listOf(RecipeIngredient(BlockType.GLASS, 1), RecipeIngredient(BlockType.GOLD_INGOT, 1)), "Alquimia"),
  )

  val villagerTrades: List<TradeOffer> = listOf(
    TradeOffer("t1", BlockType.WHEAT, 6, BlockType.EMERALD, 1, "6 Trigo → 1 Esmeralda"),
    TradeOffer("t2", BlockType.COAL, 8, BlockType.EMERALD, 1, "8 Carbón → 1 Esmeralda"),
    TradeOffer("t3", BlockType.EMERALD, 2, BlockType.IRON_PICKAXE, 1, "2 Esmeraldas → Pico de Hierro"),
    TradeOffer("t4", BlockType.EMERALD, 3, BlockType.POTION_HEAL, 2, "3 Esmeraldas → 2 Pociones de Curación"),
    TradeOffer("t5", BlockType.EMERALD, 4, BlockType.OBSIDIAN, 6, "4 Esmeraldas → 6 Obsidiana"),
    TradeOffer("t6", BlockType.EMERALD, 5, BlockType.DIAMOND, 2, "5 Esmeraldas → 2 Diamantes"),
    TradeOffer("t7", BlockType.EMERALD, 2, BlockType.ARROW, 12, "2 Esmeraldas → 12 Flechas"),
  )

  val enchantments: List<EnchantmentOption> = listOf(
    EnchantmentOption("sharpness", "Filo III", "+4 de daño cuerpo a cuerpo", xpCost = 2, bonusDamage = 4),
    EnchantmentOption("efficiency", "Eficiencia III", "Minería 2x más rápida", xpCost = 2, bonusMiningSpeed = 1.0f),
    EnchantmentOption("protection", "Protección III", "Reduce el daño recibido", xpCost = 3, bonusProtection = 4),
    EnchantmentOption("power", "Poder Arcano", "+5 daño con armas y arcos", xpCost = 4, bonusDamage = 5),
  )
}
