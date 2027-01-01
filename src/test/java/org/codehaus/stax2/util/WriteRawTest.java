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
 * Tests for {@link XMLStreamWriter2#writeRaw(String, boolean)} and its overloads:
 * default implementations, and forwarding by {@link StreamWriter2Delegate}.
 */
class WriteRawTest
{
    /** Writer that only implements the pre-4.4 methods. */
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

        @Override
        public void writeRaw(String text, int offset, int length) {
            calls.add("String:" + text.substring(offset, offset + length));
        }

        @Override
        public void writeRaw(char[] text, int offset, int length) {
            calls.add("char[]:" + new String(text, offset, length));
        }
    }

    /** Writer that only overrides the basic new method, not range overloads. */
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

    /** Writer that overrides all new methods. */
    static class FullWriter extends SupportingWriter
    {
        FullWriter(XMLStreamWriter sw) {
            super(sw);
        }

        @Override
        public void writeRaw(String text, int offset, int length, boolean closeOpenStart) {
            calls.add("String:" + text + "/" + offset + "/" + length + "/" + closeOpenStart);
        }

        @Override
        public void writeRaw(char[] text, int offset, int length, boolean closeOpenStart) {
            calls.add("char[]:" + new String(text) + "/" + offset + "/" + length + "/" + closeOpenStart);
        }
    }

    @Test
    void defaultClosingStartCallsWriteRaw() throws Exception
    {
        LegacyWriter w = new LegacyWriter(stax1Writer());
        w.writeRaw("abc", true);
        w.writeRaw("abcd", 1, 2, true);
        w.writeRaw("abcd".toCharArray(), 1, 2, true);
        assertEquals(Arrays.asList("abc", "String:bc", "char[]:bc"), w.calls);
    }

    @Test
    void defaultNotClosingStartIsUnsupported() throws Exception
    {
        LegacyWriter w = new LegacyWriter(stax1Writer());
        // must fail, instead of silently closing the start element
        UnsupportedOperationException e = assertThrows(UnsupportedOperationException.class,
                () -> w.writeRaw("\n", false));
        assertTrue(e.getMessage().contains("closeOpenStart"), e.getMessage());
        assertThrows(UnsupportedOperationException.class,
                () -> w.writeRaw("abcd", 1, 2, false));
        assertThrows(UnsupportedOperationException.class,
                () -> w.writeRaw("abcd".toCharArray(), 1, 2, false));
        assertTrue(w.calls.isEmpty());
    }

    @Test
    void defaultRangeOverloadsUseBasicMethodIfNotClosingStart() throws Exception
    {
        SupportingWriter w = new SupportingWriter(stax1Writer());
        w.writeRaw("abcd", 1, 2, false);
        w.writeRaw("efgh".toCharArray(), 1, 2, false);
        assertEquals(Arrays.asList("bc/false", "fg/false"), w.calls);
    }

    @Test
    void delegateForwardsAllArguments() throws Exception
    {
        FullWriter w = new FullWriter(stax1Writer());
        XMLStreamWriter2 delegate = new StreamWriter2Delegate(w);
        delegate.writeRaw("a", false);
        delegate.writeRaw("b", true);
        delegate.writeRaw("abcd", 1, 2, false);
        delegate.writeRaw("efgh".toCharArray(), 1, 2, true);
        assertEquals(Arrays.asList("a/false", "b/true",
                "String:abcd/1/2/false", "char[]:efgh/1/2/true"), w.calls);
    }

    private static XMLStreamWriter stax1Writer() throws XMLStreamException {
        return XMLOutputFactory.newInstance().createXMLStreamWriter(new StringWriter());
    }
}
