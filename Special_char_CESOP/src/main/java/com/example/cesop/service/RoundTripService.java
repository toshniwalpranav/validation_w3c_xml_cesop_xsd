package com.example.cesop.service;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Round-trip check: original JSON values  ->  XML  ->  parsed back values.
 * Every business value (leaf) must come back exactly the same, character by character.
 * Paths use the same names the converter writes, e.g. /payee/name or /payments/item[0]/paymentId
 */
@Service
public class RoundTripService {

    public record Result(boolean passed, int valuesChecked, List<String> differences) { }

    private final XmlValidationService validation;

    public RoundTripService(XmlValidationService validation) {
        this.validation = validation;
    }

    /** Compare original JSON with the generated XML. */
    public Result verify(JsonNode originalRoot, String xml) {
        List<String> diffs = new ArrayList<>();
        Map<String, String> expected = new LinkedHashMap<>();
        Map<String, String> actual = new LinkedHashMap<>();
        try {
            Iterator<Map.Entry<String, JsonNode>> it = originalRoot.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> f = it.next();
                collectJson(JsonXmlService.toXmlName(f.getKey()), f.getValue(), "/" + JsonXmlService.toXmlName(f.getKey()), expected);
            }
            Document doc = validation.parse(xml);
            Element root = doc.getDocumentElement();
            for (Node c = root.getFirstChild(); c != null; c = c.getNextSibling()) {
                if (c instanceof Element e) collectXml(e, "/" + e.getTagName(), actual);
            }
        } catch (Exception ex) {
            diffs.add("Round trip could not run: " + ex.getMessage());
            return new Result(false, 0, diffs);
        }
        return compare(expected, actual);
    }

    /** Compare two XML documents (used for the XML -> XML restore). */
    public Result verifyXmlToXml(String originalXml, String restoredXml) {
        try {
            Map<String, String> a = new LinkedHashMap<>();
            Map<String, String> b = new LinkedHashMap<>();
            Element ra = validation.parse(originalXml).getDocumentElement();
            Element rb = validation.parse(restoredXml).getDocumentElement();
            collectXml(ra, "/" + ra.getTagName(), a);
            collectXml(rb, "/" + rb.getTagName(), b);
            return compare(a, b);
        } catch (Exception ex) {
            return new Result(false, 0, List.of("Round trip could not run: " + ex.getMessage()));
        }
    }

    private Result compare(Map<String, String> expected, Map<String, String> actual) {
        List<String> diffs = new ArrayList<>();
        for (Map.Entry<String, String> e : expected.entrySet()) {
            if (!actual.containsKey(e.getKey())) {
                diffs.add("Missing in XML: " + e.getKey());
            } else if (!e.getValue().equals(actual.get(e.getKey()))) {
                diffs.add("Changed at " + e.getKey() + ": expected [" + show(e.getValue()) + "] but got [" + show(actual.get(e.getKey())) + "]");
            }
        }
        for (String k : actual.keySet()) {
            if (!expected.containsKey(k)) diffs.add("Extra in XML: " + k);
        }
        return new Result(diffs.isEmpty(), expected.size(), diffs);
    }

    // JSON side: null and "" both become an empty element, so both are stored as "".
    private void collectJson(String name, JsonNode v, String path, Map<String, String> out) {
        if (v == null || v.isNull()) { out.put(path, ""); return; }
        if ((v.isObject() || v.isArray()) && v.size() == 0) { out.put(path, ""); return; }
        if (v.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = v.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> f = it.next();
                String child = JsonXmlService.toXmlName(f.getKey());
                collectJson(child, f.getValue(), path + "/" + child, out);
            }
        } else if (v.isArray()) {
            for (int i = 0; i < v.size(); i++) collectJson("item", v.get(i), path + "/item[" + i + "]", out);
        } else {
            out.put(path, v.isTextual() ? v.textValue() : v.asText());
        }
    }

    // XML side: only elements with no child elements are business values (leaves).
    private void collectXml(Element e, String path, Map<String, String> out) {
        List<Element> kids = new ArrayList<>();
        for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) if (c instanceof Element k) kids.add(k);
        if (kids.isEmpty()) { out.put(path, e.getTextContent()); return; }
        int itemCount = 0;
        for (Element k : kids) {
            String n = k.getTagName();
            String childPath = "item".equals(n) ? path + "/item[" + (itemCount++) + "]" : path + "/" + n;
            collectXml(k, childPath, out);
        }
    }

    private static String show(String s) {
        StringBuilder sb = new StringBuilder();
        s.codePoints().forEach(cp -> {
            if (cp < 0x20 || cp == 0x7F) sb.append(String.format("\\u%04X", cp)); else sb.appendCodePoint(cp);
        });
        return sb.toString();
    }
}
