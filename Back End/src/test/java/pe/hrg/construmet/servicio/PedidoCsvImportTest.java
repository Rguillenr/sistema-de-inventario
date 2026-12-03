package pe.hrg.construmet.servicio;

import org.junit.jupiter.api.Test;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PedidoCsvImportTest {
    @Test
    void leeCsvDeExcelConSeparadorPuntoYComaYCamposEntreComillas() {
        var rows = PedidoV4Servicio.parseCsv("codigo_pedido;observacion;cantidad\r\nPED-1;\"Material; urgente\";4\r\n");

        assertEquals(2, rows.size());
        assertEquals("PED-1", rows.get(1).get(0));
        assertEquals("Material; urgente", rows.get(1).get(1));
        assertEquals("4", rows.get(1).get(2));
    }

    @Test
    void conservaComillasDuplicadasYSaltosDeLineaDentroDeUnCampo() {
        var rows = PedidoV4Servicio.parseCsv("codigo,observacion\nPED-1,\"Pieza \"\"especial\"\"\nrevisar\"\n");

        assertEquals(2, rows.size());
        assertEquals("Pieza \"especial\"\nrevisar", rows.get(1).get(1));
        assertTrue(rows.get(1).size() == 2);
    }

    @Test
    void leePedidosDesdeLibroXlsxYNormalizaFechasExcel() throws Exception {
        byte[] bytes;
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Pedidos");
            var header = sheet.createRow(0);
            String[] columns = {"codigo_pedido", "cliente_ruc", "fecha_emision", "sku", "codigo_modelo", "cantidad"};
            for (int i = 0; i < columns.length; i++) header.createCell(i).setCellValue(columns[i]);
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue("PED-XL-1");
            row.createCell(1).setCellValue("20123456789");
            row.createCell(2).setCellValue(java.sql.Date.valueOf(LocalDate.of(2026, 10, 20)));
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            row.getCell(2).setCellStyle(dateStyle);
            row.createCell(3).setCellValue("COMP-1");
            row.createCell(4).setCellValue("MOD-A");
            row.createCell(5).setCellValue(8d);
            workbook.write(output);
            bytes = output.toByteArray();
        }

        var rows = PedidoV4Servicio.parseExcel(bytes);

        assertEquals("fecha_emision", rows.get(0).get(2));
        assertEquals("2026-10-20", rows.get(1).get(2));
        assertEquals("8", rows.get(1).get(5));
    }
}
