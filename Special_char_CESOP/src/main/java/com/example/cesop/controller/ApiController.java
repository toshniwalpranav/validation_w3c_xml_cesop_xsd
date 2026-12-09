package com.example.cesop.controller;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import com.example.cesop.service.JsonXmlService;
import com.example.cesop.service.RoundTripService;
import com.example.cesop.service.XmlCheckException;
import com.example.cesop.service.XmlValidationService;
import com.example.cesop.service.XmlRestoreService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final JsonXmlService converter;
    private final XmlRestoreService restorer;
    private final XmlValidationService validation;
    private final RoundTripService roundTrip;

    public ApiController(JsonXmlService converter, XmlRestoreService restorer,
                         XmlValidationService validation, RoundTripService roundTrip) {
        this.converter = converter;
        this.restorer = restorer;
        this.validation = validation;
        this.roundTrip = roundTrip;
    }

    @PostMapping(value = "/convert", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> convert(@RequestBody String json) throws Exception {
        return converter.convert(json);
    }

    @PostMapping(value = "/reconvert", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> reconvert(@RequestParam("file") MultipartFile file) throws Exception {
        if (file.isEmpty()) throw new IllegalArgumentException("Please select an XML file.");
        String xml = new String(file.getBytes(), StandardCharsets.UTF_8);
        String restored = restorer.restore(xml);
        XmlValidationService.Result check = validation.validate(restored);
        RoundTripService.Result trip = roundTrip.verifyXmlToXml(xml, restored);
        if (!check.ok() || !trip.passed()) {
            List<String> problems = new ArrayList<>(check.errors());
            problems.addAll(trip.differences());
            throw new XmlCheckException("Restored XML failed validation. No file was produced.", problems);
        }
        return Map.of("fileName", "restored-xml.xml", "xml", restored, "xsd", check.xsdStatus());
    }
}
