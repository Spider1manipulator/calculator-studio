package studio.calc.store;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NotebookTest {
    @TempDir Path directory;

    @Test
    void firstLaunchUsesDarkSilentDegreeMode() {
        Notebook notebook = new Notebook(directory.resolve("notebook.json"));
        assertTrue(notebook.dark());
        assertFalse(notebook.sound());
        assertTrue(notebook.degrees());
        assertTrue(notebook.entries().isEmpty());
    }

    @Test
    void reopeningRestoresPreferencesAndNewestEntriesWithTheirOriginalAngleMode() {
        Path file = directory.resolve("用户设置/notebook.json");
        Notebook notebook = new Notebook(file);
        notebook.add("sin(90)", "1", true);
        notebook.add("cos(π)", "-1", false);
        notebook.setSound(true);
        notebook.setDark(false);
        notebook.setDegrees(false);

        Notebook restored = new Notebook(file);
        assertEquals(List.of(new Notebook.Entry("cos(π)", "-1", false),
                new Notebook.Entry("sin(90)", "1", true)), restored.entries());
        assertFalse(restored.dark());
        assertTrue(restored.sound());
        assertFalse(restored.degrees());
    }

    @Test
    void historyKeepsFiftyMostRecentResultsAfterRestart() {
        Path file = directory.resolve("notebook.json");
        Notebook notebook = new Notebook(file);
        for (int value = 1; value <= 52; value++) {
            notebook.add(String.valueOf(value), String.valueOf(value), true);
        }
        List<Notebook.Entry> entries = new Notebook(file).entries();
        assertEquals(50, entries.size());
        assertEquals("52", entries.getFirst().result());
        assertEquals("3", entries.getLast().result());
    }

    @Test
    void clearOnlyRemovesHistoryAndSnapshotsDoNotChange() {
        Path file = directory.resolve("notebook.json");
        Notebook notebook = new Notebook(file);
        notebook.setSound(true);
        notebook.add("1+2", "3", true);
        List<Notebook.Entry> original = notebook.entries();
        notebook.clear();
        assertEquals(List.of(new Notebook.Entry("1+2", "3", true)), original);
        Notebook restored = new Notebook(file);
        assertTrue(restored.entries().isEmpty());
        assertTrue(restored.sound());
    }

    @Test
    void truncatedDocumentOpensWithDefaultsAndAcceptsNewCalculations() throws IOException {
        Path file = directory.resolve("notebook.json");
        Files.writeString(file, "{\"entries\":[{");
        Notebook notebook = new Notebook(file);
        assertTrue(notebook.entries().isEmpty());
        assertTrue(notebook.dark());
        notebook.add("2²", "4", true);
        assertEquals(List.of(new Notebook.Entry("2²", "4", true)), new Notebook(file).entries());
    }

    @Test
    void invalidUtf8DoesNotPreventFutureSaves() throws IOException {
        Path file = directory.resolve("notebook.json");
        Files.write(file, new byte[] {(byte) 0xff});
        Notebook notebook = new Notebook(file);
        assertTrue(notebook.entries().isEmpty());
        notebook.add("1", "1", true);
        assertEquals(List.of(new Notebook.Entry("1", "1", true)), new Notebook(file).entries());
    }

    @Test
    void invalidFieldsDoNotDiscardTheRemainingSettingsOrValidHistory() throws IOException {
        Path file = directory.resolve("notebook.json");
        Files.writeString(file, """
                {"dark":"false", "sound":true, "degrees":null, "entries":[
                    null, 42, {"expression":false,"result":"1"},
                    {"expression":"1","result":" "}, {"expression":"1","result":2},
                    {"expression":"9","result":"9","degrees":[]},
                    {"expression":"3+4","result":"7"},
                    {"expression":"sin(0)","result":"0","degrees":false}
                ]}
                """);
        Notebook notebook = new Notebook(file);
        assertTrue(notebook.dark());
        assertTrue(notebook.sound());
        assertTrue(notebook.degrees());
        assertEquals(List.of(new Notebook.Entry("3+4", "7", true),
                new Notebook.Entry("sin(0)", "0", false)), notebook.entries());
    }

    @Test
    void invalidNewEntriesDoNotReplaceAnExistingCalculation() {
        Path file = directory.resolve("notebook.json");
        Notebook notebook = new Notebook(file);
        notebook.add("6/2", "3", true);
        notebook.add(null, "0", false);
        notebook.add("2+2", " ", true);
        assertEquals(List.of(new Notebook.Entry("6/2", "3", true)), new Notebook(file).entries());
    }

    @Test
    void independentWindowsKeepEachOthersUpdates() {
        Path file = directory.resolve("notebook.json");
        Notebook first = new Notebook(file);
        Notebook second = new Notebook(file);
        first.add("1+2", "3", true);
        second.setSound(true);
        first.setDegrees(false);
        second.add("sqrt(9)", "3", false);
        Notebook restored = new Notebook(file);
        assertEquals(List.of(new Notebook.Entry("sqrt(9)", "3", false),
                new Notebook.Entry("1+2", "3", true)), restored.entries());
        assertTrue(restored.sound());
        assertFalse(restored.degrees());
    }

    @Test
    void aNewSaveReplacesThePreviousFileWithoutModifyingItInPlace() throws IOException {
        Path file = directory.resolve("notebook.json");
        Notebook notebook = new Notebook(file);
        notebook.add("1+2", "3", true);
        Path oldVersion = Files.createLink(directory.resolve("old.json"), file);
        notebook.add("2+2", "4", true);
        assertEquals(List.of(new Notebook.Entry("1+2", "3", true)), new Notebook(oldVersion).entries());
        assertEquals("4", new Notebook(file).entries().getFirst().result());
    }

    @Test
    void unavailableDirectoryRetainsTheLastSaveAndRetriesOnNextChange() throws IOException {
        Path data = directory.resolve("data");
        Path file = data.resolve("notebook.json");
        Notebook notebook = new Notebook(file);
        notebook.add("1+2", "3", true);
        Path offline = Files.move(data, directory.resolve("offline"));
        Files.writeString(data, "unavailable");
        notebook.add("2+2", "4", true);
        assertEquals("4", notebook.entries().getFirst().result());
        assertEquals(List.of(new Notebook.Entry("1+2", "3", true)),
                new Notebook(offline.resolve("notebook.json")).entries());
        Files.move(data, directory.resolve("marker"));
        Files.move(offline, data);
        notebook.setDark(false);
        Notebook restored = new Notebook(file);
        assertEquals(List.of(new Notebook.Entry("2+2", "4", true),
                new Notebook.Entry("1+2", "3", true)), restored.entries());
        assertFalse(restored.dark());
    }

    @Test
    @ResourceLock("system-properties")
    void defaultNotebookUsesTheConfiguredDataDirectory() {
        String property = "studio.calc.dataDir";
        String previous = System.getProperty(property);
        try {
            System.setProperty(property, directory.toString());
            Notebook.openDefault().add("2+3", "5", true);
            assertEquals(List.of(new Notebook.Entry("2+3", "5", true)),
                    new Notebook(directory.resolve("notebook.json")).entries());
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
    }
}
