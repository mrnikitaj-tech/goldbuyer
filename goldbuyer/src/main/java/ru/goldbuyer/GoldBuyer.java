package ru.goldbuyer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

public class GoldBuyer implements ClientModInitializer {
    /** Покупать, только если за одну сделку дают не меньше стольких слитков. */
    private static final int MIN_GOLD = 20;
    /** Пауза между действиями в тиках (20 тиков = 1 секунда). */
    private static final int DELAY = 5;
    private static final int RESULT_SLOT = 2;

    private MerchantMenu menu;
    private int wait;
    private int selected = -1;
    private boolean done;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        if (!(client.screen instanceof MerchantScreen screen)
                || client.player == null || client.gameMode == null || client.getConnection() == null) {
            menu = null;
            return;
        }
        if (screen.getMenu() != menu) { // открыли новое окно торговли
            menu = screen.getMenu();
            wait = DELAY;
            selected = -1;
            done = false;
        }
        if (done || --wait > 0) return;
        wait = DELAY;

        MerchantOffers offers = menu.getOffers();
        if (selected < 0) {
            // Шаг 1: выбрать подходящую сделку
            for (int i = 0; i < offers.size(); i++) {
                MerchantOffer offer = offers.get(i);
                if (!offer.isOutOfStock()
                        && offer.getResult().is(Items.GOLD_INGOT)
                        && offer.getResult().getCount() >= MIN_GOLD) {
                    menu.setSelectionHint(i);
                    menu.tryMoveItems(i);
                    client.getConnection().send(new ServerboundSelectTradePacket(i));
                    if (menu.getSlot(RESULT_SLOT).hasItem()) {
                        selected = i;
                        return;
                    }
                    // не хватает оплаты: пробуем следующую сделку
                }
            }
            // список может прийти с сервера чуть позже открытия окна
            done = !offers.isEmpty();
        } else {
            // Шаг 2: забрать товар (Shift + клик по результату)
            MerchantOffer offer = offers.get(selected);
            int usesBefore = offer.getUses();
            client.gameMode.handleInventoryMouseClick(
                    menu.containerId, RESULT_SLOT, 0, ClickType.QUICK_MOVE, client.player);
            // ничего не купилось (например, инвентарь полон): останавливаемся
            done = offer.getUses() == usesBefore;
            selected = -1;
        }
    }
}
