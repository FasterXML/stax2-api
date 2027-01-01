package org.codehaus.stax2.util;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.junit.jupiter.api.Test;

import org.codehaus.stax2.XMLStreamWriter2;
import org.codehaus.stax2.ri.Stax2WriterAdapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for {@link XMLStreamWriter2#writeRaw(String, boolean)}: its default
 * implementation, and forwarding by {@link StreamWriter2Delegate}.
 */
class WriteRawTest
{
    /** Writer that only implements the pre-4.4 method. */
    static class LegacyWriter extends Stax2WriterAdapter
    {
        final List<String> calls = new ArrayList<>();

        LegacyWriter(XMLStreamWriter sw) {
            super(sw);
        }

        @Override
        public void writeRaw(String text) {
            calls.add(text);
        }
    }

    /** Writer that overrides the new method. */
    static class SupportingWriter extends LegacyWriter
    {
        SupportingWriter(XMLStreamWriter sw) {
            super(sw);
        }

        @Override
        public void writeRaw(String text, boolean closeOpenStart) {
            calls.add(text + "/" + closeOpenStart);
        }
    }

    @Test
    void defaultClosingStartCallsWriteRaw() throws Exception
    {
        LegacyWriter w = new LegacyWriter(stax1Writer());
        w.writeRaw("abc", true);
        assertEquals(Arrays.asList("abc"), w.calls);
    }

    @Test
    void defaultNotClosingStartIsUnsupported() throws Exception
    {
        LegacyWriter w = new LegacyWriter(stax1Writer());
        // must fail, instead of silently closing the start element
        UnsupportedOperationException e = assertThrows(UnsupportedOperationException.class,
                () -> w.writeRaw("\n", false));
        assertTrue(e.getMessage().contains("closeOpenStart"), e.getMessage());
        assertTrue(w.calls.isEmpty());
    }

    @Test
    void delegateForwardsBothArguments() throws Exception
    {
        SupportingWriter w = new SupportingWriter(stax1Writer());
        StreamWriter2Delegate delegate = new StreamWriter2Delegate(w);
        // constructor alone does not set the Stax2 delegate
        delegate.setParent(w);
        delegate.writeRaw("a", false);
        delegate.writeRaw("b", true);
        assertEquals(Arrays.asList("a/false", "b/true"), w.calls);
    }

    private static XMLStreamWriter stax1Writer() throws XMLStreamException {
        return XMLOutputFactory.newInstance().createXMLStreamWriter(new StringWriter());
    }
}
