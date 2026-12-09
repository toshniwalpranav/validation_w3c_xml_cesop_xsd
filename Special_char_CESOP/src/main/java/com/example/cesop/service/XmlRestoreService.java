package com.example.cesop.service;

import java.io.StringReader;
import java.io.StringWriter;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamWriter;
import org.springframework.stereotype.Service;

@Service
public class XmlRestoreService {
    public String restore(String xml) throws Exception {
        XMLInputFactory inputFactory = XMLInputFactory.newFactory();
        set(inputFactory, XMLInputFactory.SUPPORT_DTD, false);
        set(inputFactory, "javax.xml.stream.isSupportingExternalEntities", false);

        XMLStreamReader reader = inputFactory.createXMLStreamReader(new StringReader(xml));
        StringWriter output = new StringWriter();
        XMLStreamWriter writer = XMLOutputFactory.newFactory().createXMLStreamWriter(output);

        while (reader.hasNext()) {
            int event = reader.next();
            switch (event) {
                case XMLStreamConstants.START_DOCUMENT -> writer.writeStartDocument("UTF-8", "1.0");
                case XMLStreamConstants.START_ELEMENT -> {
                    String namespace = reader.getNamespaceURI();
                    String prefix = reader.getPrefix();
                    if (namespace == null || namespace.isEmpty()) writer.writeStartElement(reader.getLocalName());
                    else writer.writeStartElement(prefix == null ? "" : prefix, reader.getLocalName(), namespace);
                    for (int i = 0; i < reader.getNamespaceCount(); i++) {
                        String p = reader.getNamespacePrefix(i);
                        String uri = reader.getNamespaceURI(i);
                        if (p == null || p.isEmpty()) writer.writeDefaultNamespace(uri == null ? "" : uri);
                        else writer.writeNamespace(p, uri == null ? "" : uri);
                    }
                    for (int i = 0; i < reader.getAttributeCount(); i++) {
                        String ns = reader.getAttributeNamespace(i);
                        String p = reader.getAttributePrefix(i);
                        if (ns == null || ns.isEmpty()) writer.writeAttribute(reader.getAttributeLocalName(i), reader.getAttributeValue(i));
                        else writer.writeAttribute(p == null ? "" : p, ns, reader.getAttributeLocalName(i), reader.getAttributeValue(i));
                    }
                }
                case XMLStreamConstants.CHARACTERS, XMLStreamConstants.SPACE, XMLStreamConstants.CDATA -> writer.writeCharacters(reader.getText());
                case XMLStreamConstants.END_ELEMENT -> writer.writeEndElement();
                case XMLStreamConstants.COMMENT -> writer.writeComment(reader.getText());
                case XMLStreamConstants.END_DOCUMENT -> writer.writeEndDocument();
                default -> { }
            }
        }
        writer.flush();
        writer.close();
        reader.close();
        return output.toString();
    }

    private void set(XMLInputFactory factory, String property, Object value) {
        try { factory.setProperty(property, value); } catch (IllegalArgumentException ignored) { }
    }
}
