package cz.kso.fabric.numismatics.config;

import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.ResourceHttpMessageConverter;

import java.io.IOException;
import java.util.List;

/**
 * Keep application/zip request bodies streaming even when the generated
 * controller signature uses Resource rather than InputStreamResource.
 */
public class ZipUploadMessageConverter extends ResourceHttpMessageConverter {

    public ZipUploadMessageConverter() {
        setSupportedMediaTypes(List.of(MediaType.parseMediaType("application/zip")));
    }

    @Override
    protected boolean supports(Class<?> clazz) {
        return clazz == Resource.class;
    }

    @Override
    public boolean canWrite(Class<?> clazz, MediaType mediaType) {
        return false;
    }

    @Override
    protected Resource readInternal(Class<? extends Resource> clazz,
                                    HttpInputMessage inputMessage) throws IOException {
        return new InputStreamResource(inputMessage.getBody());
    }
}
