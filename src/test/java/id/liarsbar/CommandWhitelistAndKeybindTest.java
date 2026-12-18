package id.liarsbar;

import id.liarsbar.input.GameAction;
import id.liarsbar.input.InputTrigger;
import id.liarsbar.input.KeybindManager.PlayerKeyProfile;
import id.liarsbar.input.KeybindPreset;
import id.liarsbar.listener.ArenaChatAndCommandListener;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CommandWhitelistAndKeybindTest {

    @Test
    void nonAdminWhitelistAllowsOnlySafeSubcommands() {
        assertTrue(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/lb leave"));
        assertTrue(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/lb rules"));
        assertTrue(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/lb stats Player1"));
        assertTrue(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/lb keys"));
        assertTrue(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/liarsbar keys reset"));
        assertTrue(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/lb ready"));

        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/msg Player2 aku punya king"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/minecraft:msg Player2 bohong"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/tell Player2 halo"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/w Player2 halo"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/r halo"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/teammsg rahasia"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/say bocor"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/me bocor"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/essentials:pm Player2 hi"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/lb start"));
        assertFalse(ArenaChatAndCommandListener.isAllowedNonAdminCommand("/lb stop"));
    }

    @Test
    void keybindConflictDetectionPreventsDuplicateInSameContext() {
        PlayerKeyProfile profile = new PlayerKeyProfile(KeybindPreset.PEMULA);
        // PILIH_KARTU dan LEMPAR_KARTU berada di konteks TURN -> tidak boleh memakai trigger sama
        profile.setBinding(GameAction.PILIH_KARTU, InputTrigger.RIGHT_CLICK);
        GameAction conflict = profile.setBinding(GameAction.LEMPAR_KARTU, InputTrigger.RIGHT_CLICK);
        assertEquals(GameAction.PILIH_KARTU, conflict);

        // Konteks berbeda (TURN vs TRIGGER) boleh memakai RIGHT_CLICK
        GameAction noConflict = profile.setBinding(GameAction.TARIK_PELATUK, InputTrigger.RIGHT_CLICK);
        assertNull(noConflict);
    }

    @Test
    void keybindPromptsRenderMiniMessageKeyTagAndFallback() {
        assertEquals("<key:key.swapOffhand>", InputTrigger.SWAP_HAND.formatPrompt(true));
        assertEquals("[F]", InputTrigger.SWAP_HAND.formatPrompt(false));
        assertEquals("<key:key.use>", InputTrigger.RIGHT_CLICK.formatPrompt(true));
        assertEquals("[Klik Kanan]", InputTrigger.RIGHT_CLICK.formatPrompt(false));
    }
}
