package com.jtzn.emergency.common.export;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfContentByte;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;

/**
 * 真实 PDF 导出写入器：与 {@link WordWriter} 保持同一套调用语义（start / heading / paragraph / table），
 * 报告导出可零改动地在 Word 与 PDF 之间切换。
 * <p>
 * 中文字体自动探测：依次尝试 Windows 微软雅黑 / 黑体 / 宋体，Linux 思源黑体 / 文泉驿，
 * 全部缺失时退回内建 Helvetica —— 此时中文会显示为占位符，但<b>绝不抛异常</b>，
 * 保证任何环境都能导出结构完整的 PDF 存档。
 */
@Slf4j
public final class PdfWriter implements AutoCloseable {

    /** 候选中文字体：路径 + 是否 TTC 集合（需带索引）。 */
    private static final String[][] CJK_FONTS = {
            {"C:/Windows/Fonts/msyh.ttc,0", "1"},
            {"C:/Windows/Fonts/simhei.ttf", "0"},
            {"C:/Windows/Fonts/simsun.ttc,0", "1"},
            {"C:/Windows/Fonts/msyh.ttf", "0"},
            {"/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc,0", "1"},
            {"/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc,0", "1"},
            {"/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc,0", "1"},
            {"/System/Library/Fonts/PingFang.ttc,0", "1"},
    };

    private static final Color BRAND = new Color(22, 93, 176);
    private static final Color LINE = new Color(219, 226, 235);
    private static final Color HEAD_BG = new Color(238, 245, 253);

    private final Document document;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final Font titleFont;
    private final Font headingFont;
    private final Font bodyFont;
    private final Font metaFont;
    private final Font tableHeadFont;
    private final boolean cjkReady;

    private boolean started;

    public PdfWriter() {
        BaseFont base = detectBaseFont();
        this.cjkReady = base != null;
        if (base == null) {
            log.warn("当前环境缺少可用中文字体（已尝试微软雅黑/黑体/宋体/思源黑体/文泉驿），PDF 退回 Helvetica 兜底，中文可能显示为占位符");
            // 兜底：内建 Helvetica，保证结构完整不抛异常
            this.titleFont = new Font(Font.HELVETICA, 20, Font.BOLD, Color.BLACK);
            this.headingFont = new Font(Font.HELVETICA, 13, Font.BOLD, BRAND);
            this.bodyFont = new Font(Font.HELVETICA, 10.5f, Font.NORMAL, Color.BLACK);
            this.metaFont = new Font(Font.HELVETICA, 10, Font.NORMAL, Color.BLACK);
            this.tableHeadFont = new Font(Font.HELVETICA, 10, Font.BOLD, Color.BLACK);
        } else {
            this.titleFont = new Font(base, 20, Font.BOLD, Color.BLACK);
            this.headingFont = new Font(base, 13, Font.BOLD, BRAND);
            this.bodyFont = new Font(base, 10.5f, Font.NORMAL, Color.BLACK);
            this.metaFont = new Font(base, 10, Font.NORMAL, Color.BLACK);
            this.tableHeadFont = new Font(base, 10, Font.BOLD, Color.BLACK);
        }
        this.document = new Document(PageSize.A4, 52, 52, 56, 56);
        try {
            com.lowagie.text.pdf.PdfWriter writer = com.lowagie.text.pdf.PdfWriter.getInstance(document, out);
            // 页码事件必须在 open() 之前注册，否则首页拿不到页码
            writer.setPageEvent(new PageNumberEvent(this.bodyFont));
        } catch (DocumentException ex) {
            throw new IllegalStateException("PDF 初始化失败", ex);
        }
        document.addCreator("应急管理平台");
        document.addProducer("emergency-management PdfWriter");
    }

    /**
     * 是否成功加载到中文字体（false 表示走了内建字体兜底）。
     *
     * @return 是否支持中文
     */
    public boolean cjkReady() {
        return cjkReady;
    }

    /**
     * 写入报告标题并开启文档。
     *
     * @param title 标题
     * @return 自身，便于链式调用
     */
    public PdfWriter start(String title) {
        if (!document.isOpen()) {
            document.open();
        }
        started = true;
        Paragraph paragraph = new Paragraph(safe(title), titleFont);
        paragraph.setAlignment(Element.ALIGN_CENTER);
        paragraph.setSpacingAfter(14f);
        try {
            document.add(paragraph);
        } catch (DocumentException ex) {
            throw new IllegalStateException("PDF 标题写入失败", ex);
        }
        return this;
    }

    /**
     * 写入章节小标题。
     *
     * @param text 标题文本
     * @return 自身
     */
    public PdfWriter heading(String text) {
        ensureStarted();
        Paragraph paragraph = new Paragraph(safe(text), headingFont);
        paragraph.setSpacingBefore(12f);
        paragraph.setSpacingAfter(6f);
        try {
            document.add(paragraph);
            document.add(divider());
        } catch (DocumentException ex) {
            throw new IllegalStateException("PDF 小标题写入失败", ex);
        }
        return this;
    }

    /**
     * 写入正文段落，自动按首行缩进排版。
     *
     * @param text 正文
     * @return 自身
     */
    public PdfWriter paragraph(String text) {
        ensureStarted();
        Paragraph paragraph = new Paragraph(safe(text), bodyFont);
        paragraph.setFirstLineIndent(21f);
        paragraph.setLeading(18f);
        paragraph.setSpacingAfter(6f);
        try {
            document.add(paragraph);
        } catch (DocumentException ex) {
            throw new IllegalStateException("PDF 正文写入失败", ex);
        }
        return this;
    }

    /**
     * 写入数据表格（首行为表头，带底色）。
     *
     * @param headers 表头
     * @param rows    数据行
     * @return 自身
     */
    public PdfWriter table(List<String> headers, List<List<String>> rows) {
        ensureStarted();
        if (headers == null || headers.isEmpty()) {
            return this;
        }
        PdfPTable table = new PdfPTable(headers.size());
        table.setWidthPercentage(100);
        table.setSpacingBefore(4f);
        table.setSpacingAfter(10f);
        for (String header : headers) {
            table.addCell(cell(safe(header), tableHeadFont, HEAD_BG, true));
        }
        if (rows != null) {
            for (List<String> row : rows) {
                for (int i = 0; i < headers.size(); i++) {
                    String value = row != null && i < row.size() ? safe(row.get(i)) : "";
                    table.addCell(cell(value, metaFont, null, false));
                }
            }
        }
        try {
            document.add(table);
        } catch (DocumentException ex) {
            throw new IllegalStateException("PDF 表格写入失败", ex);
        }
        return this;
    }

    /**
     * 生成 PDF 字节流并关闭文档。
     *
     * @return PDF 字节
     */
    public byte[] toBytes() {
        if (!document.isOpen()) {
            start("");
        }
        document.close();
        return out.toByteArray();
    }

    @Override
    public void close() {
        if (document.isOpen()) {
            document.close();
        }
    }

    /**
     * 探测可用中文字体，找不到返回 null。
     *
     * @return 基础字体
     */
    private BaseFont detectBaseFont() {
        for (String[] candidate : CJK_FONTS) {
            String path = candidate[0];
            String filePart = path.contains(",") ? path.substring(0, path.indexOf(',')) : path;
            if (!new File(filePart).exists()) {
                continue;
            }
            try {
                return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception ignored) {
                // 该字体不可用，继续尝试下一个
            }
        }
        return null;
    }

    private void ensureStarted() {
        if (!started) {
            start("");
        }
    }

    private PdfPCell cell(String text, Font font, Color background, boolean bold) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorderColor(LINE);
        cell.setPadding(6f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (background != null) {
            cell.setBackgroundColor(background);
        }
        if (bold) {
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        }
        return cell;
    }

    private PdfPTable divider() {
        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);
        table.setSpacingAfter(8f);
        PdfPCell cell = new PdfPCell(new Phrase(" ", bodyFont));
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(BRAND);
        cell.setPadding(1f);
        table.addCell(cell);
        return table;
    }

    /**
     * 页码事件：在每页底部居中写入「第 X 页」。
     */
    private static final class PageNumberEvent extends PdfPageEventHelper {

        private final Font font;

        private PageNumberEvent(Font font) {
            this.font = font;
        }

        @Override
        public void onEndPage(com.lowagie.text.pdf.PdfWriter writer, Document document) {
            PdfContentByte canvas = writer.getDirectContent();
            Phrase footer = new Phrase("第 " + writer.getPageNumber() + " 页", font);
            com.lowagie.text.pdf.ColumnText.showTextAligned(canvas, Element.ALIGN_CENTER, footer,
                    (document.left() + document.right()) / 2,
                    document.bottom() - 18, 0);
        }
    }

    private String safe(String text) {
        return StringUtils.hasText(text) ? text : "";
    }
}
