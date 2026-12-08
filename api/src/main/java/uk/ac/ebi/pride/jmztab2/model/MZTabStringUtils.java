package uk.ac.ebi.pride.jmztab2.model;

import org.lifstools.mztab2.model.ExtendedParameter;
import org.lifstools.mztab2.model.Parameter;
import static uk.ac.ebi.pride.jmztab2.model.MZTabConstants.*;

/**
 * Provide a couple of functions for translate, parse and print formatted string defined in the mzTab specification.
 *
 * @author qingwei
 * @since 30/01/13
 * 
 */
public final class MZTabStringUtils {

    /**
     * Private constructor.
     */
    private MZTabStringUtils() {}
    
    /**
     * Check the string is null or blank.
     *
     * @param s a {@link java.lang.String} object.
     * @return a boolean.
     */
    public static boolean isEmpty(String s) {
        return s == null || s.trim().length() == 0;
    }

    /**
     * Translate the string to the first char is upper case, others are lower case.
     *
     * @param s a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String toCapital(String s) {
        if (isEmpty(s)) {
            return s;
        }

        if (s.length() == 1) {
            return s.toUpperCase();
        }

        String firstChar = s.substring(0, 1);
        String leftString = s.substring(1);
        return firstChar.toUpperCase().concat(leftString.toLowerCase());
    }

    /**
     * Pre-process the String object. If object is null, return null; otherwise
     * remove heading and tailing white space.
     *
     * @param target a {@link java.lang.String} object.
     * @return a {@link java.lang.String} object.
     */
    public static String parseString(String target) {
        if (target == null || target.isEmpty() || target.trim().equalsIgnoreCase(NULL)) {
            return null;
        } else {
            return target.trim();
        }
    }


    /**
     * Writes a parameter in its mzTab form, [CV label, accession, name,
     * value]. A name or value that contains a comma is put in double quotes.
     * The value of an {@link ExtendedParameter} may be a nested parameter,
     * which is written without quotes, e.g.
     * <code>[MS, MS:1000031, instrument model, [MS, MS:1001911, Q Exactive, ]]</code>;
     * the fields of an extended parameter and of its nested parameter are also
     * put in double quotes if they contain a bracket or a bar, so that they
     * can be read back.
     *
     * @param param the parameter, not null
     * @return the parameter in its mzTab form
     */
    public static String toParameterString(Parameter param) {
        boolean extended = param instanceof ExtendedParameter;
        StringBuilder sb = new StringBuilder();
        appendParameterFields(param, extended, sb);
        sb.append(", ");
        if (extended && ((ExtendedParameter) param).getValueParameter() != null) {
            Parameter nested = ((ExtendedParameter) param).getValueParameter();
            appendParameterFields(nested, true, sb);
            sb.append(", ");
            appendField(nested.getValue(), true, sb);
            sb.append("]");
        } else {
            appendField(param.getValue(), extended, sb);
        }
        sb.append("]");
        return sb.toString();
    }

    private static void appendParameterFields(Parameter param, boolean extended,
        StringBuilder sb) {
        sb.append("[");
        if (param.getCvLabel() != null) {
            sb.append(param.getCvLabel());
        }
        sb.append(", ");
        if (param.getCvAccession() != null) {
            sb.append(param.getCvAccession());
        }
        sb.append(", ");
        appendField(param.getName(), extended, sb);
    }

    private static void appendField(String field, boolean extended,
        StringBuilder sb) {
        if (field == null) {
            return;
        }
        boolean quote = field.contains(",") || (extended
            && (field.contains("[") || field.contains("]") || field.contains("|")));
        if (quote) {
            sb.append("\"").append(field).append("\"");
        } else {
            sb.append(field);
        }
    }

}
