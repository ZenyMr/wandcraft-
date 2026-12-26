package com.example.wandcraft;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;

@Mod(Wandcraft.ID)
public class Wandcraft {
    public static final String ID = "wandcraft";
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    // имя, множитель силы, множитель перезарядки
    static final RegistryObject<Item> OAK = wand("oak_wand", 1.0f, 1.0f);
    static final RegistryObject<Item> EMBER = wand("ember_wand", 1.5f, 1.0f);
    static final RegistryObject<Item> MOON = wand("moon_wand", 1.0f, 0.5f);
    static final RegistryObject<Item> ANCIENT = wand("ancient_wand", 2.0f, 0.6f);

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.wandcraft"))
            .icon(() -> new ItemStack(ANCIENT.get()))
            .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get())))
            .build());
    }

    static RegistryObject<Item> wand(String name, float power, float cooldown) {
        return ITEMS.register(name, () -> new WandItem(power, cooldown));
    }

    public Wandcraft() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        TABS.register(bus);
        Net.register();
    }
}
