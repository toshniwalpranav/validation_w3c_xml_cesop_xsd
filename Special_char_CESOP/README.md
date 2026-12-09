# CESOP JSON to XML Converter (Java 17 / Spring Boot)

## What this project does
- Upload a JSON file in the browser and convert every field, including nested objects and arrays, to XML.
- Explicitly escapes all five requested characters in XML text nodes:
  - `&` -> `&amp;`
  - `<` -> `&lt;`
  - `>` -> `&gt;`
  - `"` -> `&quot;`
  - `'` -> `&apos;`
- Displays the exact raw XML source in a text-area preview and downloads the same XML text.
- Shows a monitor with the JSON/XML element path, original character, code point and entity spelling.
- Accepts an XML file, parses entity references to text values, and writes valid XML again entirely in the browser (no API fetch required for XML-to-XML).
- Rejects XML 1.0 prohibited control characters instead of silently dropping them.

## Important: why a browser may show `&` instead of `&amp;`
An XML file opened as a web page is parsed by the browser. The browser displays the decoded text value, so the page may show `Europa & Payments GmbH` even though the actual XML source contains `Europa &amp; Payments GmbH`. This is expected XML behavior, not a failed conversion. To inspect the entity spelling, use the **Raw XML source preview** in this app or open the downloaded file in VS Code / Notepad as text. The preview is the exact string that is downloaded.

## Run on Windows
1. Install JDK 17 and Maven.
2. Extract this ZIP.
3. Open the extracted project folder in VS Code.
4. In the VS Code terminal, check `java -version` and `mvn -version` show Java 17.
5. Run:

```powershell
mvn clean package
mvn spring-boot:run
```

6. The app tries to open `http://localhost:8080/` automatically. If it does not, open that address manually.
7. Choose `example-input.json` and click **Convert JSON to XML & Download**.
8. Inspect the **Raw XML source preview**. It will visibly contain `&amp;`, `&lt;`, `&gt;`, `&quot;`, and `&apos;`.
9. For XML-to-XML, choose an XML file under Option 2 and click **Restore text values & Download XML**. This step now runs locally in the browser, so it does not depend on `/api/reconvert` and avoids the previous `Failed to fetch` network error.

## Project structure
- `src/main/java/com/example/cesop/service/JsonXmlService.java` — JSON traversal, XML generation, explicit entity escaping and character monitor.
- `src/main/java/com/example/cesop/service/XmlRestoreService.java` — secure XML parsing and serialization.
- `src/main/java/com/example/cesop/controller/ApiController.java` — REST endpoints.
- `src/main/resources/static/index.html` — browser upload UI, raw XML source preview, monitor and download.

## API
- `POST /api/convert` with `Content-Type: application/json` and raw JSON body.
- `POST /api/reconvert` with multipart form field `file` containing XML.

## CESOP note
This is a generic demonstration JSON-to-XML converter. It is not an official CESOP message generator and does not validate against the European Commission's CESOP XSD. Use the applicable official schema and business rules before any regulatory submission.


## XML-to-XML behavior
The XML-to-XML option uses the browser XML DOM parser and serializer locally. Entity references are parsed to their character values, then the serializer escapes XML-reserved characters again when writing the output. This is required for valid XML; the XML source will still show `&amp;`, `&lt;`, etc. when those characters occur in element text.


## Validation and round-trip checks
You upload only the JSON file. Right after the XML is generated, the app runs these checks automatically. If one fails, **no XML is returned** (HTTP 422 with the reasons).
1. **W3C XML 1.0 well-formed check** (strict, secure parser). Always runs.
2. **CESOP XSD validation** against every `.xsd` file in the folder `cesop-xsd/` (setting `cesop.xsd.folder`). Copy the official files there once (e.g. dip.xsd, cesop_PaymentData.xsd, commontypes.xsd, isotypes.xsd); files that include/import each other are found by file name. If the folder has no XSD files the page says "NOT CHECKED".
3. **Round trip**: the XML is parsed back and every business value is compared character by character with the original JSON value (`RoundTripService`).

Note: the XML produced from the JSON is a generic structure (`CESOPDemoReport`). It will only pass the official CESOP XSD after the JSON is mapped to the official CESOP message structure.
`POST /api/reconvert` (XML to XML) runs the same checks. Run the tests with `mvn clean test`.
