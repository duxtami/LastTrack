package LasTrack.duxtami.app.ui.glass

import LasTrack.duxtami.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastWaveIconsTest {
    @Test fun cupertinoHomeKeepsFilledAndOutlineStatesAcrossMaterialVariants() {
        assertEquals(R.drawable.ic_cupertino_home, lastWaveCupertinoSymbol("Filled.Home", true))
        assertEquals(R.drawable.ic_cupertino_home_outline, lastWaveCupertinoSymbol("Filled.Home", false))
        assertEquals(R.drawable.ic_cupertino_home_outline, lastWaveCupertinoSymbol("Outlined.Home"))
    }

    @Test fun directionalAndActionSymbolsResolveNamesWithTheSameMeaning() {
        assertEquals(R.drawable.ic_cupertino_back, lastWaveCupertinoSymbol("AutoMirrored.Filled.ArrowBack"))
        assertEquals(R.drawable.ic_cupertino_forward, lastWaveCupertinoSymbol("AutoMirrored.Filled.KeyboardArrowRight"))
        assertEquals(R.drawable.ic_cupertino_settings, lastWaveCupertinoSymbol("Filled.Settings"))
        assertEquals(R.drawable.ic_cupertino_magnifier, lastWaveCupertinoSymbol("Filled.Search"))
    }

    @Test fun specialisedMapAndTrainSymbolsKeepTheirNativeFallback() {
        assertNull(lastWaveCupertinoSymbol("Filled.Train"))
        assertNull(lastWaveCupertinoSymbol("Filled.Route"))
        assertNull(lastWaveCupertinoSymbol("custom-artwork"))
    }
}
