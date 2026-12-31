package org.codehaus.stax2.ri;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;

import org.junit.jupiter.api.Test;

import org.codehaus.stax2.XMLStreamReader2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for state {@link Stax2ReaderAdapter} keeps on top of the wrapped reader, which has to be updated by every
 * method that advances it.
 *<p>
 * Covers {@code nextTag()}, and leaving a chunked typed array read early, where the wrapped reader is already at
 * END_ELEMENT and the depth must not be decremented a second time.
 */
class Stax2ReaderAdapterTest
{
    // White space, comment and PI between tags, for nextTag() to skip
    private static final String XML = "<root> <a><!-- c --><b/></a>\n<?pi?><c></c> </root>";

    // "<name>" for START_ELEMENT, "</name>" for END_ELEMENT, each with getDepth()
    private static final List<String> EXPECTED = Arrays.asList(
        "<root> 1", "<a> 2", "<b> 3", "</b> 3", "</a> 2", "<c> 2", "</c> 2", "</root> 1");

    // Element "a" is only partially read as an int array before moving on
    private static final List<String> EXPECTED_ABANDONED = Arrays.asList(
        "</a> 2", "<b> 2", "</b> 2", "</root> 1");

    // Same, but with end of "a" already reached by the read
    private static final List<String> EXPECTED_AFTER_A = Arrays.asList(
        "<b> 2", "</b> 2", "</root> 1");

    @Test
    void depthWithNext() throws Exception
    {
        assertEquals(EXPECTED, walk(false));
    }

    @Test
    void depthWithNextTag() throws Exception
    {
        assertEquals(EXPECTED, walk(true));
    }

    @Test
    void depthAfterAbandonedChunkedReadWithNext() throws Exception
    {
        assertEquals(EXPECTED_ABANDONED, walkAbandoned("1 2 3 4 5", false));
    }

    @Test
    void depthAfterAbandonedChunkedReadWithNextTag() throws Exception
    {
        assertEquals(EXPECTED_ABANDONED, walkAbandoned("1 2 3 4 5", true));
    }

    // [stax2-api#68]: if array gets filled, END_ELEMENT must be reported regardless of what
    // (if anything) is left unread
    @Test
    void endElementAfterPartialChunkedRead() throws Exception
    {
        for (String content : new String[] { "1 2", "1 2 ", "1 2  ", "1 2 3" }) {
            for (boolean useNextTag : new boolean[] { false, true }) {
                assertEquals(EXPECTED_ABANDONED, walkAbandoned(content, useNextTag),
                        "content '"+content+"', useNextTag: "+useNextTag);
            }
        }
    }

    // But if array is not filled, the end was reached already: END_ELEMENT is not to be repeated
    @Test
    void noExtraEndElementIfArrayNotFilled() throws Exception
    {
        for (String content : new String[] { "1 2", "1 2 ", "1 2  " }) {
            for (boolean useNextTag : new boolean[] { false, true }) {
                XMLStreamReader2 sr = adapterAtA(content);
                assertEquals(2, sr.readElementAsIntArray(new int[3], 0, 3));
                assertEquals(XMLStreamConstants.END_ELEMENT, sr.getEventType());
                assertEquals(EXPECTED_AFTER_A, collectTags(sr, EXPECTED_AFTER_A.size(), useNextTag),
                        "content '"+content+"', useNextTag: "+useNextTag);
            }
        }
    }

    // Same if caller has been told about the end with -1, END_ELEMENT is not to be repeated
    @Test
    void noExtraEndElementAfterCompleteChunkedRead() throws Exception
    {
        for (String content : new String[] { "", "  ", "1", "1 2", "1 2  ", "1 2 3" }) {
            for (boolean useNextTag : new boolean[] { false, true }) {
                XMLStreamReader2 sr = adapterAtA(content);
                int[] buffer = new int[2];
                while (sr.readElementAsIntArray(buffer, 0, 2) != -1) { }
                assertEquals(EXPECTED_AFTER_A, collectTags(sr, EXPECTED_AFTER_A.size(), useNextTag),
                        "content '"+content+"', useNextTag: "+useNextTag);
            }
        }
    }

    // [stax2-api#70]: reading until END_ELEMENT must give all values
    @Test
    void chunkedReadUntilEndElement() throws Exception
    {
        for (String content : new String[] { "1", "1 2", "1 2 3", "1 2 3 4", "1 2 3 4 5" }) {
            XMLStreamReader2 sr = adapterAtA(content);
            StringBuilder values = new StringBuilder();
            int[] buffer = new int[2];
            do {
                int count = sr.readElementAsIntArray(buffer, 0, 2);
                for (int i = 0; i < count; ++i) {
                    values.append(values.length() == 0 ? "" : " ").append(buffer[i]);
                }
            } while (sr.getEventType() != XMLStreamConstants.END_ELEMENT);
            assertEquals(content, values.toString());
        }
    }

    // [stax2-api#70]: end not reached yet if array was filled, even if no content is left
    @Test
    void stateDuringChunkedRead() throws Exception
    {
        for (String content : new String[] { "1 2", "1 2  ", "1 2 3" }) {
            XMLStreamReader2 sr = adapterAfterPartialRead(content);

            assertEquals(XMLStreamConstants.CHARACTERS, sr.getEventType(), content);
            assertTrue(sr.isCharacters());
            assertTrue(sr.hasText());
            assertFalse(sr.isStartElement());
            assertFalse(sr.isEndElement());
            assertFalse(sr.isWhiteSpace());
            assertFalse(sr.hasName());
            assertEquals(2, sr.getDepth());
            sr.require(XMLStreamConstants.CHARACTERS, null, null);
            assertThrows(XMLStreamException.class,
                    () -> sr.require(XMLStreamConstants.END_ELEMENT, null, null));
            assertThrows(XMLStreamException.class,
                    () -> sr.require(XMLStreamConstants.CHARACTERS, null, "a"));

            assertEquals(XMLStreamConstants.END_ELEMENT, sr.next());
            assertEquals(XMLStreamConstants.END_ELEMENT, sr.getEventType());
            assertTrue(sr.isEndElement());
            assertFalse(sr.isCharacters());
            assertFalse(sr.hasText());
            assertTrue(sr.hasName());
            assertEquals(2, sr.getDepth());
            sr.require(XMLStreamConstants.END_ELEMENT, null, "a");
        }
    }

    // [stax2-api#70]: text is what is yet to be decoded
    @Test
    void textDuringChunkedRead() throws Exception
    {
        XMLStreamReader2 sr = adapterAfterPartialRead("1 2 345 6");

        assertEquals("345 6", sr.getText());
        assertEquals(5, sr.getTextLength());
        assertEquals("345 6", new String(sr.getTextCharacters(), sr.getTextStart(), sr.getTextLength()));
        StringWriter sw = new StringWriter();
        assertEquals(5, sr.getText(sw, true));
        assertEquals("345 6", sw.toString());

        char[] buffer = new char[4];
        assertEquals(2, sr.getTextCharacters(1, buffer, 1, 2));
        assertEquals("45", new String(buffer, 1, 2));
        assertEquals(1, sr.getTextCharacters(4, buffer, 0, 4));
        assertEquals('6', buffer[0]);
        assertEquals(0, sr.getTextCharacters(5, buffer, 0, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> sr.getTextCharacters(-1, buffer, 0, 1));

        // and accessing it must not affect the read
        int[] rest = new int[3];
        assertEquals(2, sr.readElementAsIntArray(rest, 0, 3));
        assertEquals(345, rest[0]);
        assertEquals(6, rest[1]);
        assertThrows(IllegalStateException.class, () -> sr.getText());

        XMLStreamReader2 sr2 = adapterAfterPartialRead("1 2");
        assertEquals("", sr2.getText());
        assertEquals(0, sr2.getTextLength());
    }

    @Test
    void binaryReadDuringChunkedRead() throws Exception
    {
        XMLStreamReader2 sr = adapterAfterPartialRead("1 2 3333");
        assertEquals(-1, sr.readElementAsBinary(new byte[8], 0, 8));
        assertEquals(XMLStreamConstants.END_ELEMENT, sr.getEventType());
    }

    /*
    ///////////////////////////////////////////
    // Helper methods
    ///////////////////////////////////////////
     */

    private static XMLStreamReader2 adapterFor(String xml) throws XMLStreamException
    {
        // not wrapIfNecessary(): must be the adapter even if a Stax2 impl is on classpath
        return new Stax2ReaderAdapter(XMLInputFactory.newInstance()
                .createXMLStreamReader(new StringReader(xml)));
    }

    // Adapter positioned at START_ELEMENT of "a", with given content
    private static XMLStreamReader2 adapterAtA(String content) throws XMLStreamException
    {
        XMLStreamReader2 sr = adapterFor("<root><a>"+content+"</a> <b/></root>");
        sr.nextTag();
        sr.nextTag();
        return sr;
    }

    // Same, but with 2 ints already read, filling the array
    private static XMLStreamReader2 adapterAfterPartialRead(String content) throws XMLStreamException
    {
        XMLStreamReader2 sr = adapterAtA(content);
        assertEquals(2, sr.readElementAsIntArray(new int[2], 0, 2));
        return sr;
    }

    private static List<String> walk(boolean useNextTag) throws XMLStreamException
    {
        return collectTags(adapterFor(XML), EXPECTED.size(), useNextTag);
    }

    private static List<String> walkAbandoned(String content, boolean useNextTag) throws XMLStreamException
    {
        XMLStreamReader2 sr = adapterAfterPartialRead(content);
        return collectTags(sr, EXPECTED_ABANDONED.size(), useNextTag);
    }

    private static List<String> collectTags(XMLStreamReader2 sr, int count, boolean useNextTag)
        throws XMLStreamException
    {
        List<String> result = new ArrayList<>();
        while (result.size() < count) {
            int type = useNextTag ? sr.nextTag() : sr.next();
            if (type == XMLStreamConstants.START_ELEMENT) {
                result.add("<"+sr.getLocalName()+"> "+sr.getDepth());
            } else if (type == XMLStreamConstants.END_ELEMENT) {
                result.add("</"+sr.getLocalName()+"> "+sr.getDepth());
            }
        }
        return result;
    }
}
