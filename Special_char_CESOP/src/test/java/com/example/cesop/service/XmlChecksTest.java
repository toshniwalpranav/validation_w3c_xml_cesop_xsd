package com.example.cesop.service;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class XmlChecksTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final XmlValidationService validation = new XmlValidationService("src/test/resources/xsd");
    private final RoundTripService roundTrip = new RoundTripService(validation);
    private final JsonXmlService service = new JsonXmlService(mapper, validation, roundTrip);

    private static final String BASE = """
        {"reportingPsp":{"pspId":"P1","name":"%s","country":"DE"},
         "payee":{"payeeId":"E1","name":"Acme"},
         "reportingPeriod":"2026-Q3",
         "payments":[{"paymentId":"1","payerCountry":"FR","merchantReference":"x"}]}
        """;

    @Test
    void exampleFilePassesAllChecks() throws Exception {
        String json = Files.readString(Path.of("example-input.json"), StandardCharsets.UTF_8);
        Map<String, Object> r = service.convert(json);
        @SuppressWarnings("unchecked") Map<String, Object> v = (Map<String, Object>) r.get("validation");
        assertEquals(true, v.get("wellFormedXml10"));
        assertEquals("VALID", v.get("xsd"));
        @SuppressWarnings("unchecked") Map<String, Object> t = (Map<String, Object>) r.get("roundTrip");
        assertEquals(true, t.get("passed"));
        assertTrue(r.get("xml").toString().contains("Europa &amp; Payments GmbH"));
    }

    @Test
    void allSpecialCharactersSurviveRoundTrip() throws Exception {
        // & < > " ' tab, LF, CR, accents, emoji (surrogate pair), leading/trailing spaces, XML-looking text
        String tricky = "  A&B <c> \\\"q\\\" 'a' \\t\\n\\r Zoë 日本 \\uD83D\\uDE00 &amp; &#65; <![CDATA[x]]>  ";
        Map<String, Object> r = service.convert(BASE.formatted(tricky));
        assertEquals("VALID", ((Map<?, ?>) r.get("validation")).get("xsd"));
        assertEquals(true, ((Map<?, ?>) r.get("roundTrip")).get("passed"));
        assertTrue(r.get("xml").toString().contains("&#13;"), "CR must be written as &#13;");
    }

    @Test
    void illegalXml10CharacterIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.convert(BASE.formatted("bad\\u0001char")));
    }

    @Test
    void xsdFailureStopsOutput() {
        String json = BASE.replace("\"country\":\"DE\"", "\"country\":\"Germany\"").formatted("ok");
        XmlCheckException ex = assertThrows(XmlCheckException.class, () -> service.convert(json));
        assertTrue(ex.getProblems().stream().anyMatch(p -> p.startsWith("XSD error")));
    }

    @Test
    void roundTripDetectsAChangedValue() throws Exception {
        var root = mapper.readTree(BASE.formatted("Muller & Sons"));
        String xml = service.convert(BASE.formatted("Muller & Sons")).get("xml").toString();
        assertTrue(roundTrip.verify(root, xml).passed());
        String tampered = xml.replace("Muller &amp; Sons", "Muller and Sons");
        RoundTripService.Result bad = roundTrip.verify(root, tampered);
        assertFalse(bad.passed());
        assertTrue(bad.differences().get(0).contains("/reportingPsp/name"));
    }

    @Test
    void notWellFormedXmlIsReported() {
        var r = validation.validate("<a>Tom & Jerry</a>");
        assertFalse(r.wellFormed());
        assertFalse(r.ok());
    }

    private static final String MAIN_XSD = """
        <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema">
          <xs:include schemaLocation="types.xsd"/>
          <xs:element name="a"><xs:complexType><xs:sequence>
            <xs:element name="code" type="Code"/>
          </xs:sequence></xs:complexType></xs:element>
        </xs:schema>""";
    private static final String TYPES_XSD = """
        <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema">
          <xs:simpleType name="Code"><xs:restriction base="xs:string"><xs:pattern value="[A-Z]{2}"/></xs:restriction></xs:simpleType>
        </xs:schema>""";

    @Test
    void xsdFilesInFolderAreUsedAutomatically_includeFileFound() throws Exception {
        Path dir = Files.createTempDirectory("xsd");
        Files.writeString(dir.resolve("types.xsd"), TYPES_XSD);
        Files.writeString(dir.resolve("main.xsd"), MAIN_XSD);
        XmlValidationService v = new XmlValidationService(dir.toString());
        assertEquals("VALID", v.validate("<a><code>DE</code></a>").xsdStatus());
        assertEquals("INVALID", v.validate("<a><code>Germany</code></a>").xsdStatus());
    }

    @Test
    void emptyXsdFolderSkipsOnlyTheXsdStep() throws Exception {
        XmlValidationService none = new XmlValidationService("no-such-folder");
        JsonXmlService svc = new JsonXmlService(mapper, none, new RoundTripService(none));
        Map<String, Object> r = svc.convert("{\"vatNumber\":\"DE1 & 2\",\"extra\":{\"date\":\"2026-01-01\"}}");
        assertTrue(String.valueOf(((Map<?, ?>) r.get("validation")).get("xsd")).startsWith("NOT CHECKED"));
        assertEquals(true, ((Map<?, ?>) r.get("roundTrip")).get("passed"));
    }
}
