package org.ferreiratechlab.leitordepdfseguro.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/**
 * Testes unitários para PinSecurityUtils.
 *
 * Usa Robolectric porque o código depende de android.util.Base64 e de um SharedPreferences que
 * realmente guarde os valores: com mocks, o hash salvo nunca era relido na verificação.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class PinSecurityUtilsTest {

    private static final String PIN = "123456";

    private SharedPreferences prefs;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        prefs = context.getSharedPreferences("PinSecurityUtilsTest", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
    }

    @Test
    public void testSavePinGeneratesHashAndSalt() {
        PinSecurityUtils.savePin(prefs, PIN);
        String firstHash = prefs.getString("AppPinHash", null);
        String firstSalt = prefs.getString("AppPinSalt", null);
        assertNotNull(firstHash);
        assertNotNull(firstSalt);
        assertFalse("PIN em texto puro não pode ser salvo", prefs.contains("AppPin"));

        PinSecurityUtils.savePin(prefs, PIN);
        assertNotEquals("Salt deve ser aleatório", firstSalt, prefs.getString("AppPinSalt", null));
        assertNotEquals(firstHash, prefs.getString("AppPinHash", null));
    }

    @Test
    public void testVerifyPinSucceedsWithHashedPin() {
        PinSecurityUtils.savePin(prefs, PIN);

        assertTrue(PinSecurityUtils.verifyAndMigratePin(prefs, PIN));
    }

    @Test
    public void testIncorrectPinReturnsFalse() {
        PinSecurityUtils.savePin(prefs, PIN);

        assertFalse(PinSecurityUtils.verifyAndMigratePin(prefs, "654321"));
    }

    @Test
    public void testVerifyReturnsFalseWhenNoPinConfigured() {
        assertFalse(PinSecurityUtils.verifyAndMigratePin(prefs, PIN));
    }

    @Test
    public void testHasConfiguredPinDetectsModernHash() {
        PinSecurityUtils.savePin(prefs, PIN);

        assertTrue(PinSecurityUtils.hasConfiguredPin(prefs));
    }

    @Test
    public void testHasConfiguredPinDetectsLegacyPlaintextPin() {
        prefs.edit().putString("AppPin", PIN).commit();

        assertTrue(PinSecurityUtils.hasConfiguredPin(prefs));
    }

    @Test
    public void testHasConfiguredPinReturnsFalseWhenEmpty() {
        assertFalse(PinSecurityUtils.hasConfiguredPin(prefs));
    }

    @Test
    public void testAutoMigrateRemovesPlaintextAndCreateHash() {
        prefs.edit().putString("AppPin", PIN).commit();

        assertTrue(PinSecurityUtils.verifyAndMigratePin(prefs, PIN));
        assertFalse(prefs.contains("AppPin"));
        assertTrue(prefs.contains("AppPinHash"));
    }

    @Test
    public void testProactiveMigrationRemovesPlaintextWithoutLogin() {
        prefs.edit().putString("AppPin", PIN).commit();

        assertTrue(PinSecurityUtils.migrateLegacyPinIfNeeded(prefs));
        assertFalse(prefs.contains("AppPin"));
        assertTrue(prefs.contains("AppPinHash"));
        assertTrue(prefs.contains("AppPinSalt"));
    }

    @Test
    public void testLockoutRejectsEvenCorrectPinAndSuccessResetsCount() {
        PinSecurityUtils.savePin(prefs, PIN);
        for (int i = 0; i < 4; i++) assertFalse(PinSecurityUtils.verifyPinWithLockout(prefs, "000000"));
        assertFalse(PinSecurityUtils.isLockedOut(prefs));
        assertFalse(PinSecurityUtils.verifyPinWithLockout(prefs, "000000"));

        assertTrue(PinSecurityUtils.isLockedOut(prefs));
        assertFalse(PinSecurityUtils.verifyPinWithLockout(prefs, PIN));

        prefs.edit().putLong(PinSecurityUtils.PREF_LOCKOUT_UNTIL, 0).commit();
        assertTrue(PinSecurityUtils.verifyPinWithLockout(prefs, PIN));
        assertEquals(0, prefs.getInt(PinSecurityUtils.PREF_FAILED_ATTEMPTS, 0));
    }
}
