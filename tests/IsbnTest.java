import com.vanlinux.katalog.Isbn;
public class IsbnTest {
    private static void eq(String actual,String expected){if(!java.util.Objects.equals(actual,expected))throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args){
        eq(Isbn.canonical("0-306-40615-2"),"9780306406157");
        eq(Isbn.canonical("978-0-306-40615-7"),"9780306406157");
        eq(Isbn.canonical("0-8044-2957-x"),"9780804429573");
        eq(Isbn.canonical("9780306406158"),null);
        eq(Isbn.canonical("0306406153"),null);
        eq(Isbn.canonical("4006381333931"),null);
        eq(Isbn.canonical("9791090636071"),"9791090636071");
        eq(Isbn.canonical(null),null);
        System.out.println("ISBN: 8 pruebas correctas");
    }
}
