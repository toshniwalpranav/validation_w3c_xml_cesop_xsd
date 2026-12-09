package com.example.cesop.service;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.ls.LSInput;
import org.w3c.dom.ls.LSResourceResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

/**
 * Runs automatically right after XML is generated:
 *   1. W3C XML 1.0 well-formedness check (strict, secure parser).
 *   2. CESOP XSD validation. The XSD files are read from a fixed folder (default: cesop-xsd/),
 *      so the user only uploads the JSON file.
 */
@Service
public class XmlValidationService {

    public record Result(boolean wellFormed, String xsdStatus, List<String> errors) {
        public boolean ok() { return errors.isEmpty(); }
    }

    private final File xsdFolder;

    public XmlValidationService(@Value("${cesop.xsd.folder:cesop-xsd}") String xsdFolder) {
        this.xsdFolder = new File(xsdFolder == null || xsdFolder.isBlank() ? "cesop-xsd" : xsdFolder.trim());
    }

    public Result validate(String xml) {
        List<String> errors = new ArrayList<>();
        boolean wellFormed = checkWellFormed(xml, errors);
        String xsdStatus;
        if (!wellFormed) {
            xsdStatus = "NOT RUN (XML is not well-formed)";
        } else {
            Map<String, byte[]> xsds = loadXsds(errors);
            if (xsds.isEmpty() && errors.isEmpty()) {
                xsdStatus = "NOT CHECKED (no .xsd files in folder '" + xsdFolder.getPath() + "')";
            } else if (xsds.isEmpty()) {
                xsdStatus = "NOT RUN";
            } else {
                xsdStatus = checkXsd(xml, errors, xsds) ? "VALID" : "INVALID";
            }
        }
        return new Result(wellFormed, xsdStatus, errors);
    }

    /** Parses the XML into a DOM using a secure parser. Used by the round trip too. */
    public Document parse(String xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setXIncludeAware(false);
        f.setExpandEntityReferences(false);
        var builder = f.newDocumentBuilder();
        builder.setErrorHandler(new ThrowingHandler());
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    private boolean checkWellFormed(String xml, List<String> errors) {
        try {
            parse(xml);
            return true;
        } catch (Exception ex) {
            errors.add("Not well-formed XML 1.0: " + ex.getMessage());
            return false;
        }
    }

    private Map<String, byte[]> loadXsds(List<String> errors) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        File[] list = xsdFolder.isDirectory() ? xsdFolder.listFiles((d, n) -> n.toLowerCase().endsWith(".xsd")) : null;
        if (list == null) return files;
        Arrays.sort(list);
        try {
            for (File f : list) files.put(f.getName(), Files.readAllBytes(f.toPath()));
        } catch (Exception ex) {
            errors.add("Could not read XSD files: " + ex.getMessage());
            files.clear();
        }
        return files;
    }

    private boolean checkXsd(String xml, List<String> errors, Map<String, byte[]> xsds) {
        try {
            SchemaFactory sf = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            sf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            sf.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            // xs:include / xs:import files are found by file name inside the XSD folder.
            sf.setResourceResolver(new FolderResolver(xsds));
            List<Source> sources = new ArrayList<>();
            for (String name : mainSchemas(xsds)) {
                StreamSource s = new StreamSource(new ByteArrayInputStream(xsds.get(name)));
                s.setSystemId("xsd:/" + name);
                sources.add(s);
            }
            Schema schema = sf.newSchema(sources.toArray(new Source[0]));
            Validator v = schema.newValidator();
            v.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            v.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            v.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            int before = errors.size();
            v.setErrorHandler(new ErrorHandler() {
                public void warning(SAXParseException e) { }
                public void error(SAXParseException e) { errors.add(format(e)); }
                public void fatalError(SAXParseException e) { errors.add(format(e)); }
            });
            v.validate(new StreamSource(new StringReader(xml)));
            return errors.size() == before;
        } catch (Exception ex) {
            errors.add("XSD validation could not run: " + ex.getMessage());
            return false;
        }
    }

    private static String format(SAXParseException e) {
        return "XSD error (line " + e.getLineNumber() + ", col " + e.getColumnNumber() + "): " + e.getMessage();
    }

    /** Files that no other file includes/imports (via schemaLocation) are the main schemas. */
    static List<String> mainSchemas(Map<String, byte[]> files) {
        List<String> main = new ArrayList<>();
        for (String name : files.keySet()) {
            boolean referenced = false;
            Pattern p = Pattern.compile("schemaLocation\\s*=\\s*[\"'][^\"']*" + Pattern.quote(name) + "[\"']");
            for (Map.Entry<String, byte[]> other : files.entrySet()) {
                if (other.getKey().equals(name)) continue;
                if (p.matcher(new String(other.getValue(), StandardCharsets.UTF_8)).find()) { referenced = true; break; }
            }
            if (!referenced) main.add(name);
        }
        if (main.isEmpty()) main.addAll(files.keySet());
        return main;
    }

    private static class FolderResolver implements LSResourceResolver {
        private final Map<String, byte[]> files;
        FolderResolver(Map<String, byte[]> files) { this.files = files; }

        @Override
        public LSInput resolveResource(String type, String namespaceURI, String publicId, String systemId, String baseURI) {
            if (systemId == null) return null;
            String name = systemId.replace('\\', '/');
            name = name.substring(name.lastIndexOf('/') + 1);
            byte[] data = files.get(name);
            if (data == null) return null;
            return new Input(publicId, "xsd:/" + name, baseURI, new ByteArrayInputStream(data));
        }
    }

    private static class Input implements LSInput {
        private String publicId, systemId, baseURI; private InputStream in;
        Input(String publicId, String systemId, String baseURI, InputStream in) {
            this.publicId = publicId; this.systemId = systemId; this.baseURI = baseURI; this.in = in;
        }
        public java.io.Reader getCharacterStream() { return null; }
        public void setCharacterStream(java.io.Reader r) { }
        public InputStream getByteStream() { return in; }
        public void setByteStream(InputStream b) { in = b; }
        public String getStringData() { return null; }
        public void setStringData(String d) { }
        public String getSystemId() { return systemId; }
        public void setSystemId(String id) { systemId = id; }
        public String getPublicId() { return publicId; }
        public void setPublicId(String id) { publicId = id; }
        public String getBaseURI() { return baseURI; }
        public void setBaseURI(String b) { baseURI = b; }
        public String getEncoding() { return null; }
        public void setEncoding(String e) { }
        public boolean getCertifiedText() { return false; }
        public void setCertifiedText(boolean c) { }
    }

    private static class ThrowingHandler implements ErrorHandler {
        public void warning(SAXParseException e) { }
        public void error(SAXParseException e) throws SAXParseException { throw e; }
        public void fatalError(SAXParseException e) throws SAXParseException { throw e; }
    }
}
