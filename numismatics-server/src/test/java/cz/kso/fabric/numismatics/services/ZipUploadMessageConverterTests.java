package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.numismatics.config.ZipUploadMessageConverter;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.mock.http.MockHttpInputMessage;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.*;

class ZipUploadMessageConverterTests {

    @Test
    void read_ZipResource_UsesOriginalStreamWithoutBuffering() throws Exception {
        var converter = new ZipUploadMessageConverter();
        var zip = MediaType.parseMediaType("application/zip");
        var input = new ByteArrayInputStream(new byte[] {1, 2, 3});
        var request = new MockHttpInputMessage(input);
        request.getHeaders().setContentType(zip);

        assertTrue(converter.canRead(Resource.class, zip));
        assertFalse(converter.canRead(Resource.class, MediaType.APPLICATION_OCTET_STREAM));
        assertFalse(converter.canWrite(Resource.class, zip));

        var resource = converter.read(Resource.class, request);
        assertInstanceOf(InputStreamResource.class, resource);
        assertEquals(3, input.available());
        try (var stream = resource.getInputStream()) {
            assertArrayEquals(new byte[] {1, 2, 3}, stream.readAllBytes());
        }
    }
}
