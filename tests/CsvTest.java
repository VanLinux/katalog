import com.vanlinux.katalog.Csv;
import java.util.List;
public class CsvTest {
    public static void main(String[] args) {
        var rows = List.of(List.of("Título", "Autor", "Nota"), List.of("El, libro", "Ana \"A\"", "uno\ndos"), List.of("ñ", "", "😀"));
        if (!Csv.parse(Csv.write(rows)).equals(rows)) throw new AssertionError("roundtrip");
        if (!Csv.parse("\uFEFFTítulo;Autor\r\nLibro;Ana\r\n").equals(List.of(List.of("Título","Autor"), List.of("Libro","Ana")))) throw new AssertionError("semicolon/BOM");
        if (!Csv.parse("a,b,\r\n").equals(List.of(List.of("a","b","")))) throw new AssertionError("empty");
        try { Csv.parse("a,\"b"); throw new AssertionError("invalid"); } catch (IllegalArgumentException expected) {}
        System.out.println("CSV: 4 pruebas correctas");
    }
}
