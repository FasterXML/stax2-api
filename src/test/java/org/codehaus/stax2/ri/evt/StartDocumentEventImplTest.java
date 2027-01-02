package org.codehaus.stax2.ri.evt;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Encoding defaults and declarations for {@link StartDocumentEventImpl} (stax2-api#13).
 */
public class StartDocumentEventImplTest
{
    @Test
    public void testNoDeclaration() throws Exception
    {
        StartDocumentEventImpl event = readStart(XMLInputFactory.newInstance()
                .createXMLStreamReader(new StringReader("<root/>")));
        assertEquals("UTF-8", event.getCharacterEncodingScheme());
        assertFalse(event.encodingSet());
        assertFalse(writeDeclaration(event).contains("encoding="));
    }

    @Test
    public void testDetectedEncoding() throws Exception
    {
        byte[] xml = "\uFEFF<root/>".getBytes(StandardCharsets.UTF_16LE);
        XMLStreamReader reader = XMLInputFactory.newInstance()
                .createXMLStreamReader(new ByteArrayInputStream(xml));
        String detected = reader.getEncoding();
        StartDocumentEventImpl event = readStart(reader);
        assertNotNull(detected);
        assertEquals(detected, event.getCharacterEncodingScheme());
        assertFalse(event.encodingSet());
        assertFalse(writeDeclaration(event).contains("encoding="));
    }

    @Test
    public void testDeclaredEncoding() throws Exception
    {
        String xml = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><root/>";
        StartDocumentEventImpl event = readStart(XMLInputFactory.newInstance()
                .createXMLStreamReader(new StringReader(xml)));
        assertEquals("ISO-8859-1", event.getCharacterEncodingScheme());
        assertTrue(event.encodingSet());
        assertTrue(writeDeclaration(event).contains("encoding=\"ISO-8859-1\""));
    }

    @Test
    public void testFactoryEncoding() throws Exception
    {
        StartDocumentEventImpl implicit = new StartDocumentEventImpl(null);
        StartDocumentEventImpl empty = new StartDocumentEventImpl(null, "");
        StartDocumentEventImpl explicit = new StartDocumentEventImpl(null, "UTF-8");
        assertEquals("UTF-8", implicit.getCharacterEncodingScheme());
        assertFalse(implicit.encodingSet());
        assertEquals(implicit, empty);
        assertEquals(implicit.hashCode(), empty.hashCode());
        assertNotEquals(implicit, explicit);
        assertTrue(explicit.encodingSet());
        assertTrue(writeDeclaration(explicit).contains("encoding=\"UTF-8\""));
    }

    private static StartDocumentEventImpl readStart(XMLStreamReader reader)
        throws XMLStreamException
    {
        try {
            return new StartDocumentEventImpl(null, reader);
        } finally {
            reader.close();
        }
    }

    private static String writeDeclaration(StartDocumentEventImpl event)
        throws XMLStreamException
    {
        StringWriter out = new StringWriter();
        event.writeAsEncodedUnicode(out);
        return out.toString();
    }
}
