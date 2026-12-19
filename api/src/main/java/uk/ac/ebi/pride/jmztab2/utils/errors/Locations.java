package uk.ac.ebi.pride.jmztab2.utils.errors;

import java.util.Map;
import org.lifstools.mztab2.model.ValidationLocation;
import org.lifstools.mztab2.model.ValidationLocation.SectionEnum;

/**
 * Factory methods for {@link ValidationLocation} instances.
 */
public final class Locations {

    private static final String GENERAL_GROUP = "general";
    private static final Map<SectionEnum, String> TABLE_NAMES = Map.of(
        SectionEnum.SML, "small molecule summary",
        SectionEnum.SMF, "small molecule feature",
        SectionEnum.SME, "small molecule evidence");

    /** The root of a JSON path, as in {@code $.metadata.mzTab-ID}. */
    public static final String JSON_ROOT = "$";

    private Locations() {
    }

    /**
     * Location in JSON input, e.g. {@code $.metadata.ms_run[0].scan_polarity}.
     *
     * @param jsonPath the JSON path, starting with {@code $}
     * @return a location with only the element path set
     */
    public static ValidationLocation jsonPath(String jsonPath) {
        return new ValidationLocation().elementPath(jsonPath);
    }

    /**
     * Location of a metadata key, e.g. {@code sample[1]-species[1]}.
     *
     * @param key the full MTD key
     * @return a location in section MTD with key and group set
     */
    public static ValidationLocation metadataKey(String key) {
        return new ValidationLocation().section(SectionEnum.MTD).metadataKey(key).metadataGroup(groupOf(key));
    }

    /**
     * Location of a whole metadata group, e.g. {@code sample}.
     *
     * @param group the metadata group
     * @return a location in section MTD with only the group set
     */
    public static ValidationLocation metadataGroup(String group) {
        return new ValidationLocation().section(SectionEnum.MTD).metadataGroup(group);
    }

    /**
     * Location of a table cell.
     *
     * @param section  the table section
     * @param rowIndex 0-based index in the model list of the table
     * @param column   the column name, or null if the row as a whole is meant
     * @return the location
     */
    public static ValidationLocation tableCell(SectionEnum section, int rowIndex, @jakarta.annotation.Nullable String column) {
        return new ValidationLocation().section(section).rowIndex(rowIndex).column(column);
    }

    /**
     * Location of a column in a table header.
     *
     * @param headerSection the header section (SMH, SFH or SEH)
     * @param column        the column name
     * @return the location
     */
    public static ValidationLocation headerColumn(SectionEnum headerSection, String column) {
        return new ValidationLocation().section(headerSection).column(column);
    }

    /**
     * Location that names only a section.
     *
     * @param section the section
     * @return the location
     */
    public static ValidationLocation section(SectionEnum section) {
        return new ValidationLocation().section(section);
    }

    /**
     * The metadata group of a key: its prefix before the first '[', or
     * "general" if the key has no '['.
     *
     * @param key the full MTD key
     * @return the group
     */
    public static String groupOf(String key) {
        int bracket = key.indexOf('[');
        return bracket < 0 ? GENERAL_GROUP : key.substring(0, bracket);
    }

    /**
     * Maps a line prefix to its section.
     *
     * @param linePrefix one of MTD, SMH, SML, SFH, SMF, SEH, SME, COM (case-insensitive)
     * @return the section, or null for any other prefix
     */
    public static SectionEnum sectionOf(String linePrefix) {
        if (linePrefix == null) {
            return null;
        }
        switch (linePrefix.toUpperCase(java.util.Locale.ROOT)) {
            case "MTD":
                return SectionEnum.MTD;
            case "SMH":
                return SectionEnum.SMH;
            case "SML":
                return SectionEnum.SML;
            case "SFH":
                return SectionEnum.SFH;
            case "SMF":
                return SectionEnum.SMF;
            case "SEH":
                return SectionEnum.SEH;
            case "SME":
                return SectionEnum.SME;
            case "COM":
                return SectionEnum.COM;
            default:
                return null;
        }
    }

    /**
     * The name of a table section in messages, e.g. "small molecule summary"
     * for SML.
     *
     * @param section a section
     * @return the table's name, or null if the section is not a table
     */
    public static String tableName(SectionEnum section) {
        return TABLE_NAMES.get(section);
    }

    /**
     * Where a message is, for a message that has no line: the metadata key
     * ({@code instrument[2]-name}), the table cell
     * ({@code best_id_confidence_measure in small molecule summary row 2}),
     * {@code metadata section}, {@code section SMH}, the metadata group
     * ({@code metadata assay}) or, without a location, {@code file}. A
     * location in JSON input is its JSON path, e.g.
     * {@code $.metadata.ms_run[0].scan_polarity}.
     *
     * @param location a location, may be null
     * @return the description, never null
     */
    public static String describe(ValidationLocation location) {
        if (location == null) {
            return "file";
        }
        if (location.getElementPath() != null && location.getElementPath().startsWith(JSON_ROOT)) {
            return location.getElementPath();
        }
        if (location.getMetadataKey() != null) {
            return location.getMetadataKey();
        }
        String tableName = tableName(location.getSection());
        if (tableName != null) {
            StringBuilder sb = new StringBuilder();
            if (location.getColumn() != null) {
                sb.append(location.getColumn()).append(" in ");
            }
            sb.append(tableName);
            if (location.getRowIndex() != null) {
                sb.append(" row ").append(location.getRowIndex() + 1);
            }
            return sb.toString();
        }
        if (location.getMetadataGroup() != null) {
            return "metadata " + location.getMetadataGroup();
        }
        if (location.getSection() == SectionEnum.MTD) {
            return "metadata section";
        }
        if (location.getSection() != null
            && location.getSection() != SectionEnum.FILE) {
            return "section " + location.getSection().name();
        }
        return "file";
    }
}
