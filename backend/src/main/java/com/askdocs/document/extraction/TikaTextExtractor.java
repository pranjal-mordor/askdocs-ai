package com.askdocs.document.extraction;

import com.askdocs.exception.DocumentProcessingException;
import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;

@Component
public class TikaTextExtractor {

    public ExtractedDocument extract(byte[] content) {
        try (ByteArrayInputStream stream = new ByteArrayInputStream(content)) {
            BodyContentHandler handler = new BodyContentHandler(-1);
            AutoDetectParser parser = new AutoDetectParser();
            parser.parse(stream, handler, new Metadata(), new ParseContext());
            return ExtractedDocument.of(handler.toString());
        } catch (IOException | SAXException | TikaException e) {
            throw new DocumentProcessingException("Failed to extract text using Tika.", e);
        }
    }
}
