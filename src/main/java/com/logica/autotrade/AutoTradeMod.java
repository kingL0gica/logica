package com.logica.autotrade;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraft.client.gui.screen.inventory.MerchantScreen;
import net.minecraft.client.gui.screen.inventory.WorkbenchScreen;
import net.minecraft.entity.merchant.villager.VillagerEntity;
import net.minecraft.inventory.container.ClickType;
import net.minecraft.inventory.container.MerchantContainer;
import net.minecraft.inventory.container.WorkbenchContainer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.MerchantOffer;
import net.minecraft.util.Hand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.text.StringTextComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Mod(AutoTradeMod.MODID)
public class AutoTradeMod {
    public static final String MODID = "autotrade";

    public AutoTradeMod() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::onClientSetup);
    }

    private void onClientSetup(FMLClientSetupEvent event) {}

    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT, bus = Bus.FORGE)
    public static class ClientEvents {
        private static boolean enabled = false;
        private static final Set<UUID> recentlyInteracted = new HashSet<>();
        private static int interactCooldown = 0;
        private static boolean craftTriggered = false;

        @SubscribeEvent
        public static void onKey(InputEvent.KeyInputEvent event) {
            if (event.getKey() == GLFW.GLFW_KEY_G && event.getAction() == GLFW.GLFW_PRESS) {
                enabled = !enabled;
                ClientPlayerEntity player = Minecraft.getInstance().player;
                if (player != null) {
                    player.displayClientMessage(new StringTextComponent("AutoTrade " + (enabled ? "ON" : "OFF")), true);
                }
            }
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !enabled) return;

            Minecraft mc = Minecraft.getInstance();
            ClientPlayerEntity player = mc.player;
            if (mc.level == null || player == null) return;

            if (interactCooldown > 0) interactCooldown--;

            if (isGoldInventoryFull(player) && !craftTriggered) {
                player.sendChatMessage("/craft");
                craftTriggered = true;
                return;
            }

            if (mc.screen instanceof WorkbenchScreen) {
                autoCraftGoldBlocks(mc);
                craftTriggered = false;
                return;
            }

            if (mc.screen instanceof MerchantScreen) {
                tradeOnlyGoodGoldDeals((MerchantScreen) mc.screen);
                return;
            }

            if (interactCooldown > 0) return;

            AxisAlignedBB box = player.getBoundingBox().inflate(3.5D);
            List<VillagerEntity> villagers = mc.level.getEntitiesOfClass(VillagerEntity.class, box);
            for (VillagerEntity villager : villagers) {
                UUID id = villager.getUUID();
                if (recentlyInteracted.contains(id)) continue;
                mc.gameMode.interactAt(player, villager, villager.position(), Hand.MAIN_HAND);
                mc.gameMode.interact(player, villager, Hand.MAIN_HAND);
                recentlyInteracted.add(id);
                interactCooldown = 8;
                break;
            }

            if (recentlyInteracted.size() > 100) {
                recentlyInteracted.clear();
            }
        }

        private static boolean isGoldInventoryFull(ClientPlayerEntity player) {
            for (ItemStack stack : player.inventory.items) {
                if (stack.isEmpty()) return false;
                Item item = stack.getItem();
                if (item != Items.GOLD_INGOT) return false;
            }
            return true;
        }

        private static void tradeOnlyGoodGoldDeals(MerchantScreen screen) {
            MerchantContainer container = screen.getMenu();
            ClientPlayerEntity player = Minecraft.getInstance().player;
            if (player == null) return;

            for (int i = 0; i < container.getOffers().size(); i++) {
                MerchantOffer offer = container.getOffers().get(i);
                ItemStack costA = offer.getCostA();
                ItemStack costB = offer.getCostB();

                boolean goldOnly = costA.getItem() == Items.GOLD_INGOT && (costB.isEmpty() || costB.getItem() == Items.GOLD_INGOT);
                if (!goldOnly) continue;

                int currentCost = costA.getCount();
                int baseCost = offer.getBaseCostA().getCount();
                if (currentCost > baseCost) continue;
                if (offer.isOutOfStock()) continue;

                container.setSelectionHint(i);
                Minecraft.getInstance().gameMode.handleInventoryButtonClick(container.containerId, i);
                Minecraft.getInstance().gameMode.handleInventoryMouseClick(container.containerId, 2, 0, ClickType.QUICK_MOVE, player);
            }
        }

        private static void autoCraftGoldBlocks(Minecraft mc) {
            if (!(mc.player.containerMenu instanceof WorkbenchContainer)) return;
            WorkbenchContainer container = (WorkbenchContainer) mc.player.containerMenu;
            if (mc.gameMode == null) return;

            for (int i = 1; i <= 9; i++) {
                ItemStack slot = container.getSlot(i).getItem();
                if (slot.isEmpty() || slot.getItem() != Items.GOLD_INGOT) {
                    return;
                }
            }

            mc.gameMode.handleInventoryMouseClick(container.containerId, 0, 0, ClickType.QUICK_MOVE, mc.player);
        }
    }
}
