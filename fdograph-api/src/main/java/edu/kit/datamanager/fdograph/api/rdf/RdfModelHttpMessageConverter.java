package edu.kit.datamanager.fdograph.api.rdf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.RDFWriter;
import org.apache.jena.riot.RIOT;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;

/** Writes a Jena {@link Model} in whichever syntax the content negotiation chose. */
public class RdfModelHttpMessageConverter extends AbstractHttpMessageConverter<Model> {

    public RdfModelHttpMessageConverter() {
        super(StandardCharsets.UTF_8, RdfFormats.mediaTypes().toArray(new org.springframework.http.MediaType[0]));
    }

    @Override
    protected boolean supports(Class<?> clazz) {
        return Model.class.isAssignableFrom(clazz);
    }

    @Override
    protected boolean canRead(org.springframework.http.MediaType mediaType) {
        return false;
    }

    @Override
    protected Model readInternal(Class<? extends Model> clazz, HttpInputMessage inputMessage)
            throws HttpMessageNotReadableException {
        throw new HttpMessageNotReadableException("RDF is only written, never read", inputMessage);
    }

    @Override
    protected void writeInternal(Model model, HttpOutputMessage outputMessage)
            throws IOException, HttpMessageNotWritableException {
        var contentType = outputMessage.getHeaders().getContentType();
        var format = RdfFormats.formatFor(contentType)
                .orElseThrow(() -> new HttpMessageNotWritableException("No RDF syntax for " + contentType));
        // @prefix rather than the SPARQL-style PREFIX Jena 6 defaults to, which older parsers lack
        RDFWriter.source(model)
                .format(format)
                .set(RIOT.symTurtleDirectiveStyle, "at")
                .output(outputMessage.getBody());
    }
}