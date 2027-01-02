package org.osmlocal.plans;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

public class IncomingFilePluginTest {

    private static String read(String content, int max) throws Exception {
        return IncomingFilePlugin.text(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), max);
    }

    @Test
    public void rendLeTexteAccentsCompris() throws Exception {
        assertEquals("<gpx>Étape</gpx>", read("<gpx>Étape</gpx>", 1000));
    }

    @Test
    public void refuseUnFichierTropGros() throws Exception {
        assertNull(read("0123456789", 9));
        assertEquals("0123456789", read("0123456789", 10));
    }
}
