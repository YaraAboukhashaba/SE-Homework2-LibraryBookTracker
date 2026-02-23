import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

public class LibraryBookTracker {

    // ===== Custom Exceptions =====
    static class BookCatalogException extends Exception {
        public BookCatalogException(String message) { super(message); }
    }
    static class InvalidISBNException extends BookCatalogException {
        public InvalidISBNException(String message) { super(message); }
    }
    static class DuplicateISBNException extends BookCatalogException {
        public DuplicateISBNException(String message) { super(message); }
    }
    static class MalformedBookEntryException extends BookCatalogException {
        public MalformedBookEntryException(String message) { super(message); }
    }
    static class InsufficientArgumentsException extends BookCatalogException {
        public InsufficientArgumentsException(String message) { super(message); }
    }
    static class InvalidFileNameException extends BookCatalogException {
        public InvalidFileNameException(String message) { super(message); }
    }

    // ===== Model =====
    static class Book {
        final String title;
        final String author;
        final String isbn;
        final int copies;

        Book(String title, String author, String isbn, int copies) {
            this.title = title;
            this.author = author;
            this.isbn = isbn;
            this.copies = copies;
        }

        static Book parseAndValidateLine(String line) throws BookCatalogException {
            String[] parts = line.split(":", -1);
            if (parts.length != 4) {
                throw new MalformedBookEntryException("Line must have 4 fields (Title:Author:ISBN:Copies).");
            }
            String title = parts[0].trim();
            String author = parts[1].trim();
            String isbn = parts[2].trim();
            String copiesStr = parts[3].trim();

            validateFields(title, author, isbn, copiesStr);

            int copies;
            try {
                copies = Integer.parseInt(copiesStr);
            } catch (NumberFormatException e) {
                throw new MalformedBookEntryException("Copies is not a valid integer.");
            }
            if (copies <= 0) throw new MalformedBookEntryException("Copies must be > 0.");

            return new Book(title, author, isbn, copies);
        }

        static Book parseAndValidateRecordArg(String arg) throws BookCatalogException {
            // title:author:isbn:copies
            String[] parts = arg.split(":", -1);
            if (parts.length != 4) {
                throw new MalformedBookEntryException("New record must be in format title:author:isbn:copies.");
            }
            String title = parts[0].trim();
            String author = parts[1].trim();
            String isbn = parts[2].trim();
            String copiesStr = parts[3].trim();

            validateFields(title, author, isbn, copiesStr);

            int copies;
            try {
                copies = Integer.parseInt(copiesStr);
            } catch (NumberFormatException e) {
                throw new MalformedBookEntryException("Copies is not a valid integer.");
            }
            if (copies <= 0) throw new MalformedBookEntryException("Copies must be > 0.");

            return new Book(title, author, isbn, copies);
        }

        static void validateFields(String title, String author, String isbn, String copiesStr) throws BookCatalogException {
            if (title.isEmpty()) throw new MalformedBookEntryException("Title is empty.");
            if (author.isEmpty()) throw new MalformedBookEntryException("Author is empty.");

            if (isbn.length() != 13) throw new InvalidISBNException("ISBN must be exactly 13 digits.");
            for (int i = 0; i < isbn.length(); i++) {
                if (!Character.isDigit(isbn.charAt(i))) {
                    throw new InvalidISBNException("ISBN must contain only digits.");
                }
            }

            if (copiesStr.isEmpty()) throw new MalformedBookEntryException("Copies is empty.");
        }

        String toCatalogLine() {
            return title + ":" + author + ":" + isbn + ":" + copies;
        }
    }

    // ===== Stats =====
    static class Stats {
        int validRecordsProcessed = 0;
        int searchResults = 0;
        int booksAdded = 0;
        int errorsEncountered = 0;
    }

    public static void main(String[] args) {
        Stats stats = new Stats();
        Path catalogPath = null;

        try {
            // 1) args length
            if (args == null || args.length < 2) {
                throw new InsufficientArgumentsException("Fewer than two command-line arguments.");
            }

            // 2) catalog file name validation
            String catalogFile = args[0];
            if (!catalogFile.endsWith(".txt")) {
                throw new InvalidFileNameException("Catalog file must end with .txt");
            }

            catalogPath = Paths.get(catalogFile);

            // 3) auto-create directories + file
            ensureFileExists(catalogPath);

            // Prepare log file path (same directory)
            Path logPath = getErrorsLogPath(catalogPath);

            // 4) read and parse catalog (skip invalid lines but log them)
            List<Book> books = readCatalog(catalogPath, logPath, stats);

            // 5) decide operation
            String op = args[1];

            if (looksLikeNewRecord(op)) {
                // Add book
                Book newBook;
                try {
                    newBook = Book.parseAndValidateRecordArg(op);
                } catch (BookCatalogException ex) {
                    stats.errorsEncountered++;
                    logError(logPath, op, ex);
                    throw ex;
                }

                books = addBookSorted(books, newBook);
                writeCatalog(catalogPath, books);

                stats.booksAdded = 1;

                // Print added book in columns
                printHeader();
                printBook(newBook);
            } else if (is13DigitNumber(op)) {
                // ISBN search
                List<Book> matches = books.stream()
                        .filter(b -> b.isbn.equals(op))
                        .collect(Collectors.toList());

                if (matches.size() > 1) {
                    DuplicateISBNException ex = new DuplicateISBNException("More than one book found with ISBN: " + op);
                    stats.errorsEncountered++;
                    logError(logPath, op, ex);
                    throw ex;
                }

                stats.searchResults = matches.size();
                printHeader();
                for (Book b : matches) printBook(b);

            } else {
                // Title keyword search
                String keyword = op.toLowerCase();
                List<Book> matches = books.stream()
                        .filter(b -> b.title.toLowerCase().contains(keyword))
                        .collect(Collectors.toList());

                stats.searchResults = matches.size();
                printHeader();
                for (Book b : matches) printBook(b);
            }

            // Print stats
            System.out.println();
            System.out.println("Valid records processed: " + stats.validRecordsProcessed);
            System.out.println("Search results: " + stats.searchResults);
            System.out.println("Books added: " + stats.booksAdded);
            System.out.println("Errors encountered: " + stats.errorsEncountered);

        } catch (BookCatalogException ex) {
            // user-friendly
            System.out.println("Error: " + ex.getMessage());
        } catch (IOException ex) {
            // IO errors (also log if possible)
            System.out.println("I/O Error: " + ex.getMessage());
        } catch (Exception ex) {
            // catch-all
            System.out.println("Unexpected Error: " + ex.getMessage());
        } finally {
            // Mandatory final message
            System.out.println("Thank you for using the Library Book Tracker.");
        }
    }

    // ===== Helpers =====

    static boolean is13DigitNumber(String s) {
        if (s == null || s.length() != 13) return false;
        for (int i = 0; i < s.length(); i++) if (!Character.isDigit(s.charAt(i))) return false;
        return true;
    }

    static boolean looksLikeNewRecord(String s) {
        if (s == null) return false;
        // must have exactly 3 ':' separators
        int count = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ':') count++;
        return count == 3;
    }

    static void ensureFileExists(Path catalogPath) throws IOException {
        Path parent = catalogPath.getParent();
        if (parent != null && !Files.exists(parent)) {
            Files.createDirectories(parent);
        }
        if (!Files.exists(catalogPath)) {
            Files.createFile(catalogPath);
        }
    }

    static Path getErrorsLogPath(Path catalogPath) {
        Path parent = catalogPath.getParent();
        if (parent == null) return Paths.get("errors.log");
        return parent.resolve("errors.log");
    }

    static void logError(Path logPath, String offendingText, Exception ex) {
        String line = "[" + LocalDateTime.now() + "] INVALID: \"" + offendingText + "\" - "
                + ex.getClass().getSimpleName() + ": " + ex.getMessage();
        try (FileWriter fw = new FileWriter(logPath.toFile(), true);
             BufferedWriter bw = new BufferedWriter(fw)) {
            bw.write(line);
            bw.newLine();
        } catch (IOException ignored) {
            // if logging fails, we don't crash
        }
    }

    static List<Book> readCatalog(Path catalogPath, Path logPath, Stats stats) throws IOException {
        List<Book> books = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(catalogPath)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                try {
                    Book b = Book.parseAndValidateLine(line);
                    books.add(b);
                    stats.validRecordsProcessed++;
                } catch (BookCatalogException ex) {
                    stats.errorsEncountered++;
                    logError(logPath, line, ex);
                    // continue to next line
                }
            }
        }
        // keep internal list sorted by title
        books.sort(Comparator.comparing(b -> b.title.toLowerCase()));
        return books;
    }

    static void writeCatalog(Path catalogPath, List<Book> books) throws IOException {
        List<String> lines = books.stream().map(Book::toCatalogLine).collect(Collectors.toList());
        Files.write(catalogPath, lines, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.CREATE);
    }

    static List<Book> addBookSorted(List<Book> books, Book newBook) {
        List<Book> out = new ArrayList<>(books);
        out.add(newBook);
        out.sort(Comparator.comparing(b -> b.title.toLowerCase()));
        return out;
    }

    static void printHeader() {
        System.out.printf("%-30s %-20s %-15s %5s%n", "Title", "Author", "ISBN", "Copies");
        System.out.println("--------------------------------------------------------------------------");
    }

    static void printBook(Book b) {
        System.out.printf("%-30s %-20s %-15s %5d%n",
                trimTo(b.title, 30),
                trimTo(b.author, 20),
                trimTo(b.isbn, 15),
                b.copies);
    }

    static String trimTo(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, Math.max(0, max - 3)) + "...";
    }
}