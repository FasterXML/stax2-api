package org.codehaus.stax2.util;

import java.io.StringWriter;

import javax.xml.stream.XMLOutputFactory;

import org.junit.jupiter.api.Test;

import org.codehaus.stax2.XMLStreamWriter2;
import org.codehaus.stax2.ri.Stax2WriterAdapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StreamWriter2DelegateTest
{
    // [stax2-api#75]: constructor did not set delegate used for Stax2 methods
    @Test
    void stax2MethodsUsableAfterConstruction() throws Exception
    {
        StringWriter out = new StringWriter();
        XMLStreamWriter2 w = new StreamWriter2Delegate(Stax2WriterAdapter.wrapIfNecessary(
                XMLOutputFactory.newInstance().createXMLStreamWriter(out)));
        w.writeStartElement("root");
        w.writeInt(42);
        w.writeEndElement();
        w.flush();
        assertEquals("<root>42</root>", out.toString());
    }
}
