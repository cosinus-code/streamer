/*
 * Copyright 2025 Cosinus Software
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package org.cosinus.strim.api.transform.test;

import org.cosinus.strim.api.transform.TransformBinaryStreamerHandler;
import org.cosinus.strim.api.transform.csv.CsvToDocBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.csv.CsvToExcelBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.csv.CsvToPdfBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.doc.DocToImageBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.doc.DocToPdfBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.doc.DocToTxtBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.excel.ExcelToCsvBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.excel.ExcelToPdfBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.html.HtmlToPdfBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.image.ImageToSvgBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.pdf.PdfToSvgBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.svg.SvgToPdfBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.svg.SvgToImageBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.json.JsonToXmlBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.xml.XmlToJsonBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.doc.DocToHtmlBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.txt.TxtToHtmlBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.csv.CsvToHtmlBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.html.HtmlToDocBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.html.HtmlToImageBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.html.HtmlToTxtBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.image.ImageToImageBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.image.ImageToPdfBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.pdf.PdfToDocBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.pdf.PdfToImageBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.pdf.PdfToTxtBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.txt.TxtToDocBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.txt.TxtToImageBinaryStreamerTransformer;
import org.cosinus.strim.api.transform.txt.TxtToPdfBinaryStreamerTransformer;
import org.cosinus.swing.boot.SpringSwingBootApplication;
import org.cosinus.swing.boot.SwingApplicationFrame;
import org.springframework.context.annotation.Import;

/**
 * Test application loading the transform handler with all the transformers of streamer-api.
 * <p>
 * It is in its own package, so it doesn't scan the other test classes,
 * and the beans are imported explicitly.
 */
@SpringSwingBootApplication
@Import({
    TransformBinaryStreamerHandler.class,
    CsvToExcelBinaryStreamerTransformer.class,
    ExcelToCsvBinaryStreamerTransformer.class,
    ImageToImageBinaryStreamerTransformer.class,
    ImageToPdfBinaryStreamerTransformer.class,
    ExcelToPdfBinaryStreamerTransformer.class,
    CsvToPdfBinaryStreamerTransformer.class,
    DocToPdfBinaryStreamerTransformer.class,
    DocToImageBinaryStreamerTransformer.class,
    PdfToDocBinaryStreamerTransformer.class,
    PdfToImageBinaryStreamerTransformer.class,
    HtmlToPdfBinaryStreamerTransformer.class,
    CsvToDocBinaryStreamerTransformer.class,
    TxtToDocBinaryStreamerTransformer.class,
    TxtToPdfBinaryStreamerTransformer.class,
    TxtToImageBinaryStreamerTransformer.class,
    DocToTxtBinaryStreamerTransformer.class,
    PdfToTxtBinaryStreamerTransformer.class,
    HtmlToTxtBinaryStreamerTransformer.class,
    HtmlToImageBinaryStreamerTransformer.class,
    HtmlToDocBinaryStreamerTransformer.class,
    CsvToHtmlBinaryStreamerTransformer.class,
    TxtToHtmlBinaryStreamerTransformer.class,
    DocToHtmlBinaryStreamerTransformer.class,
    XmlToJsonBinaryStreamerTransformer.class,
    JsonToXmlBinaryStreamerTransformer.class,
    SvgToImageBinaryStreamerTransformer.class,
    SvgToPdfBinaryStreamerTransformer.class,
    PdfToSvgBinaryStreamerTransformer.class,
    ImageToSvgBinaryStreamerTransformer.class
})
public class TransformTestApplication extends SwingApplicationFrame {

    @Override
    protected void loadContent() {
    }
}
