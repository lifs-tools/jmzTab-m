/* 
 * Copyright 2018 LIFS Tools Consortium.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.lifstools.mztab2.cli;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.lifstools.mztab2.html.HtmlReportOptions;
import org.lifstools.mztab2.html.MzTabHtmlWriter;
import org.lifstools.mztab2.html.PlotlyMode;
import org.lifstools.mztab2.io.MzTabFileParser;
import org.lifstools.mztab2.io.MzTabNonValidatingWriter;
import org.lifstools.mztab2.io.json.MzTabJsonReader;
import org.lifstools.mztab2.io.json.MzTabJsonWriter;
import org.lifstools.mztab2.model.MzTab;
import org.lifstools.mztab2.model.ValidationMessage;
import uk.ac.ebi.pride.jmztab2.utils.errors.Locations;
import static org.lifstools.mztab2.model.ValidationMessage.MessageTypeEnum.ERROR;
import static org.lifstools.mztab2.model.ValidationMessage.MessageTypeEnum.WARN;
import org.lifstools.mztab2.validation.CvMappingValidator;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Properties;
import java.util.stream.Collectors;
import jakarta.xml.bind.JAXBException;
import org.apache.commons.cli.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabError;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorType;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorTypeMap;
import uk.ac.ebi.pride.jmztab2.utils.errors.ValidationStrictness;

/**
 * <p>
 * MZTabCommandLine class.</p>
 *
 * @author qingwei
 * @author nilshoffmann
 * @since 17/09/13
 *
 */
public class MZTabCommandLine {

    private static final String HTML_OPT = "toHtml";
    private static final String HTML_PLOTLY_OPT = "htmlPlotly";
    private static final String STRICT_OPT = "strict";

    // ValidationMessage.code holds MZTabError.toString(): "[Warn-1043] line 12: ..."
    private static final Pattern MESSAGE_CODE = Pattern.compile("^(\\[[A-Za-z]+-\\d+\\])");
    private static final Logger LOGGER = LoggerFactory.getLogger(
        MZTabCommandLine.class);

    private static String getAppInfo() throws IOException {
        Properties p = new Properties();
        p.load(MZTabCommandLine.class.getResourceAsStream(
            "/application.properties"));
        StringBuilder sb = new StringBuilder();
        String buildDate = p.getProperty("app.build.date", "no build date");
        if (!"no build date".equals(buildDate)) {
            Instant instant = Instant.ofEpochMilli(Long.parseLong(buildDate));
            buildDate = instant.toString();
        }
        /*
         *Property keys are in src/main/resources/application.properties
         */
        sb.append("Running ").
            append(p.getProperty("app.name", "undefined app")).
            append("\n\r").
            append(" version: '").
            append(p.getProperty("app.version", "unknown version")).
            append("'").
            append("\n\r").
            append(" build-date: '").
            append(buildDate).
            append("'").
            append("\n\r").
            append(" scm-location: '").
            append(p.getProperty("scm.location", "no scm location")).
            append("'").
            append("\n\r").
            append(" commit: '").
            append(p.getProperty("scm.commit.id", "no commit id")).
            append("'").
            append("\n\r").
            append(" branch: '").
            append(p.getProperty("scm.branch", "no branch")).
            append("'").
            append("\n\r");
        return sb.toString();
    }

    /**
     * <p>
     * Runs the command line parser for mzTab, including validation.</p>
     *
     * @param args an array of {@link java.lang.String} objects.
     * @throws java.lang.Exception if any.
     */
    @SuppressWarnings("static-access")
    public static void main(String[] args) throws Exception {
        MZTabErrorTypeMap typeMap = new MZTabErrorTypeMap();
        CommandLineParser parser = new PosixParser();
        Options options = new Options();
        String logLevelOpt = addLogLevelOption(options);
        String verboseOpt = addVerboseOption(options);
        String helpOpt = addHelpOption(options);
        String versionOpt = addVersionOption(options);
        String msgOpt = addMessageOption(options);
        String outOpt = addOutFileOption(options);
        String checkOpt = addCheckOption(options);
        String levelOpt = addLevelOption(options);
        String serializeOpt = addSerializeOption(options);
        String deserializeOpt = addDeserializeOption(options);
        String checkSemanticOpt = addCheckSemanticOption(options);
        addHtmlOption(options);
        addHtmlPlotlyOption(options);
        addStrictOption(options);

        //TODO add option to set whether extra terms not defined in mapping file create a warning or error
//        options.addOption()
        // Parse command line
        CommandLine line = parser.parse(options, args);
        if (line.getOptions().length == 0 || line.hasOption(helpOpt)) {
            HelpFormatter formatter = new HelpFormatter();
            formatter.printHelp("jmztabm-cli", options);
        } else if (line.hasOption(msgOpt)) {
            handleMsgOption(line, msgOpt, typeMap);
        } else if (line.hasOption(versionOpt)) {
            LOGGER.info(getAppInfo());
        } else {
            if (line.hasOption(logLevelOpt)) {
                handleLogLevelOption(line.getOptionValue(logLevelOpt));
            } else if (line.hasOption(verboseOpt)) {
                handleVerboseOption();
            } else {
                LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
                LOGGER.info("Using default global logger level: '{}'", ctx.getLogger(Logger.ROOT_LOGGER_NAME).getLevel());
            }
            boolean hadErrorsOrWarnings = handleValidationOptions(line, outOpt,
                levelOpt, serializeOpt,
                deserializeOpt, checkOpt, checkSemanticOpt);
            if (hadErrorsOrWarnings) {
                System.exit(1);
            }
        }
    }

    protected static String addVersionOption(Options options) {
        String versionOpt = "version";
        options.addOption("v", versionOpt, false, "Print version information.");
        return versionOpt;
    }

    protected static String addHelpOption(Options options) {
        String helpOpt = "help";
        options.addOption("h", helpOpt, false, "Print help message.");
        return helpOpt;
    }

    protected static String addCheckSemanticOption(Options options) throws IllegalArgumentException {
        String checkSemanticOpt = "s";
        Option checkSemanticOption = OptionBuilder.
            withLongOpt("checkSemantic").
            isRequired(false).
            hasOptionalArgs(1).
            withDescription("Example: -s /path/to/mappingFile.xml. Use the provided mapping file for semantic validation. If no mapping file is provided, the default one will be used. Requires an active internet connection!").
            create(checkSemanticOpt);
        options.addOption(checkSemanticOption);
        return checkSemanticOpt;
    }

    protected static String addDeserializeOption(Options options) {
        String deserializeOpt = "fromJson";
        options.addOption(null, deserializeOpt, false,
            "Example: --fromJson. Will parse inFile as JSON and write mzTab representation to disk. Requires validation to be successful!");
        return deserializeOpt;
    }

    protected static String addSerializeOption(Options options) {
        String serializeOpt = "toJson";
        options.addOption(null, serializeOpt, false,
            "Example: --toJson. Will write a json representation of inFile to disk. Requires validation to be successful!");
        return serializeOpt;
    }

    protected static String addHtmlOption(Options options) {
        Option html = new Option(null, HTML_OPT, true,
            "Example: --toHtml [report.html]. Will write an interactive, self-contained HTML report of inFile "
            + "and its validation messages (structural, and semantic with -s). Without a file name, "
            + "<inFile name>.html is written to the current directory. Written even if validation fails.");
        html.setOptionalArg(true);
        html.setArgName("file");
        options.addOption(html);
        return HTML_OPT;
    }

    protected static String addHtmlPlotlyOption(Options options) {
        options.addOption(null, HTML_PLOTLY_OPT, true,
            "Example: --htmlPlotly inline|cdn|none. How --toHtml provides Plotly for the plots: 'inline' (default) "
            + "bundles it into the report, 'cdn' keeps the report small, the report then loads Plotly from "
            + "cdn.plot.ly when opened, 'none' omits the plots.");
        return HTML_PLOTLY_OPT;
    }

    protected static String addStrictOption(Options options) {
        options.addOption(null, STRICT_OPT, false,
            "Example: -c in.mzTab --strict. Strict validation, e.g. for repositories: the run fails (exit code 1) "
            + "on any warning of the structural or the semantic validation, as on an error, whatever -l is "
            + "(-l Error is raised to Warn, so that warnings are found). Info messages do not fail the run. "
            + "The messages keep their codes and levels.");
        return STRICT_OPT;
    }

    /**
     * The level of the validation: with {@code --strict}, at least Warn, so
     * that the warnings that fail a strict run are collected.
     *
     * @param line the command line
     * @param level the level chosen with -l, or the default
     * @return the level to validate at
     */
    protected static MZTabErrorType.Level validationLevel(CommandLine line, MZTabErrorType.Level level) {
        if (line.hasOption(STRICT_OPT) && (level == null || level == MZTabErrorType.Level.Error)) {
            LOGGER.info("--{}: validating at level 'Warn' instead of '{}', so that warnings are found",
                STRICT_OPT, level == null ? MZTabErrorType.Level.Error : level);
            return MZTabErrorType.Level.Warn;
        }
        return level;
    }

    /**
     * Which messages fail the run: with {@code --strict}, errors and
     * warnings; without it, the warnings and errors that the level lets in
     * (Info and Warn: both; Error: errors only), as before.
     *
     * @param line the command line
     * @param level the level of the validation
     * @return the strictness of the run
     */
    protected static ValidationStrictness strictness(CommandLine line, MZTabErrorType.Level level) {
        if (line.hasOption(STRICT_OPT)) {
            return ValidationStrictness.STRICT;
        }
        return ValidationStrictness.forValidationLevel(level == null ? MZTabErrorType.Level.Error : level);
    }

    protected static String addLevelOption(Options options) {
        String levelOpt = "l";
        options.addOption(levelOpt, "level", true,
            "Choose validation level (Info, Warn, Error), default level is Info!");
        return levelOpt;
    }
    
    protected static String addLogLevelOption(Options options) {
        String levelOpt = "logLevel";
        options.addOption(null, levelOpt, true,
            "Choose verbosity of logging level (Trace, Debug, Info, Warn, Error), default level is Info! Debug and Trace are written to stderr.");
        return levelOpt;
    }

    protected static String addVerboseOption(Options options) {
        String verboseOpt = "verbose";
        options.addOption(null, verboseOpt, false,
            "Show what the parser and the validators do (debug log of jmzTab-m) on stderr. Use --logLevel Trace for more.");
        return verboseOpt;
    }

    /**
     * Sets the loggers of jmzTab-m to DEBUG; the libraries stay at their level.
     */
    protected static void handleVerboseOption() {
        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        ctx.getLogger("org.lifstools").setLevel(Level.DEBUG);
        ctx.getLogger("uk.ac.ebi.pride.jmztab2").setLevel(Level.DEBUG);
    }
    
    protected static String addCheckOption(Options options) throws IllegalArgumentException {
        String checkOpt = "c";
        Option checkSemanticOption = OptionBuilder.
            withLongOpt("check").
            isRequired(false).
            hasArgs(1).
            withDescription("Example: -c /path/to/file.mztab. Check and validate the provided a mzTab file.").
            create(checkOpt);
        options.addOption(checkSemanticOption);
        return checkOpt;
    }

    protected static String addOutFileOption(Options options) {
        String outOpt = "o";
        options.addOption(outOpt, "outFile", true,
            "Example: -o \"output.txt\". Record validation messages into outfile. If not set, print validation messages to stdout/stderr.");
        return outOpt;
    }

    protected static String addMessageOption(Options options) throws IllegalArgumentException {
        String msgOpt = "message";
        Option msgOption = OptionBuilder.withLongOpt("message").hasArgs(1).
            withDescription(
                "Example: -m 1002. Print validation message detail information based on error code.").
            create("m");
        options.addOption(msgOption);
        return msgOpt;
    }
    
    protected static void handleLogLevelOption(String logLevel) {
        if (logLevel != null) {
           LOGGER.info("Setting global logger level to: {}", logLevel.toUpperCase());
           LOGGER.info("Setting org.lifs-tools logger level to: {}", logLevel.toUpperCase());
           LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
           switch(logLevel.toUpperCase()) {
               case "INFO":
                ctx.getLogger(Logger.ROOT_LOGGER_NAME).setLevel(Level.INFO);
                ctx.getLogger("org.lifstools").setLevel(Level.INFO);
                ctx.getLogger("uk.ac.ebi.pride.jmztab2").setLevel(Level.INFO);
                break;   
               case "WARN":
                ctx.getLogger(Logger.ROOT_LOGGER_NAME).setLevel(Level.WARN);
                ctx.getLogger("org.lifstools").setLevel(Level.WARN);
                ctx.getLogger("uk.ac.ebi.pride.jmztab2").setLevel(Level.WARN);
                break;
               case "ERROR":
                ctx.getLogger(Logger.ROOT_LOGGER_NAME).setLevel(Level.ERROR);
                ctx.getLogger("org.lifstools").setLevel(Level.ERROR);
                ctx.getLogger("uk.ac.ebi.pride.jmztab2").setLevel(Level.ERROR);
                break;
               case "DEBUG":
                ctx.getLogger(Logger.ROOT_LOGGER_NAME).setLevel(Level.DEBUG);
                ctx.getLogger("org.lifstools").setLevel(Level.DEBUG);
                ctx.getLogger("uk.ac.ebi.pride.jmztab2").setLevel(Level.DEBUG);
                break;
               case "TRACE":
                ctx.getLogger(Logger.ROOT_LOGGER_NAME).setLevel(Level.TRACE);
                ctx.getLogger("org.lifstools").setLevel(Level.TRACE);
                ctx.getLogger("uk.ac.ebi.pride.jmztab2").setLevel(Level.TRACE);
                break;
               default:
                LOGGER.warn("Unknown log level '{}', keeping the default", logLevel);
                break;
           }
        }
    }

    protected static boolean handleValidationOptions(CommandLine line,
        String outOpt, String levelOpt, String serializeOpt,
        String deserializeOpt, String checkOpt, String checkSemanticOpt) throws IOException, JAXBException, IllegalArgumentException, URISyntaxException {
        File outFile = null;
        if (line.hasOption(outOpt)) {
            outFile = new File(line.getOptionValue(outOpt));
            LOGGER.info("Redirecting validator output to file {}", outFile);
        }

        PrintStream stdout = System.out;
        PrintStream stderr = System.err;
        PrintStream out = System.out;
        try {
            if (outFile != null) {
                out = new PrintStream(new BufferedOutputStream(
                    new FileOutputStream(outFile, false)), true, "UTF8");
            }
            System.setOut(out);
            System.setErr(out);
            LOGGER.info(getAppInfo());
            MZTabErrorType.Level level = MZTabErrorType.Level.Info;
            if (line.hasOption(levelOpt)) {
                level = MZTabErrorType.findLevel(line.getOptionValue(
                    levelOpt));
                LOGGER.info("Validator set to level '{}'", level);
            } else {
                LOGGER.info(
                    "Validator set to default level '{}'", level);
            }
            boolean serializeToJson = false;
            if (line.hasOption(serializeOpt)) {
                serializeToJson = true;
            }

            boolean deserializeFromJson = false;
            if (line.hasOption(deserializeOpt)) {
                deserializeFromJson = true;
            }
            return handleValidation(line, checkOpt, out, level,
                checkSemanticOpt,
                serializeToJson, deserializeFromJson);
        } catch (IOException ex) {
            LOGGER.error(
                "Caught an IO Exception: ", ex);
            return true;
        } finally {
            // Restore the console before closing a stream opened here, so
            // that anything reported afterwards is not written to a closed
            // stream; closing System.out itself would swallow it, too.
            System.setOut(stdout);
            System.setErr(stderr);
            if (outFile != null) {
                out.close();
            }
        }
    }

    protected static void handleMsgOption(CommandLine line, String msgOpt,
        MZTabErrorTypeMap typeMap) throws NumberFormatException {
        String[] values = line.getOptionValues(msgOpt);
        Integer code = Integer.valueOf(values[0]);
        MZTabErrorType type = typeMap.getType(code);

        if (type == null) {
            LOGGER.warn(
                "Could not find MZTabErrorType for code:" + code);
        } else {
            LOGGER.info("MZTabErrorType for code {}: {}", code, type);
        }
    }

    protected static boolean handleValidation(CommandLine line, String checkOpt,
        PrintStream outFile, MZTabErrorType.Level level, String checkSemanticOpt,
        boolean toJson, boolean fromJson) throws URISyntaxException, JAXBException, IllegalArgumentException, IOException {
        boolean errorsOrWarnings = false;
        level = validationLevel(line, level);
        ValidationStrictness strictness = strictness(line, level);
        if (line.hasOption(checkOpt)) {
            String value = line.getOptionValue(checkOpt);
            if (value == null) {
                throw new IllegalArgumentException("No input file provided for validation!");
            }
            File inFile = new File(value.trim());
            PlotlyMode plotlyMode = PlotlyMode.INLINE;
            if (line.hasOption(HTML_PLOTLY_OPT)) {
                String modeValue = line.getOptionValue(HTML_PLOTLY_OPT);
                try {
                    plotlyMode = PlotlyMode.valueOf(modeValue.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException | NullPointerException ex) {
                    LOGGER.error("Invalid value '{}' for --{}: use inline, cdn or none", modeValue, HTML_PLOTLY_OPT);
                    return true;
                }
            }
            List<MZTabError> jsonMessages = List.of();
            if (fromJson) {
                File tmpFile = new File(inFile.getParentFile(),
                    inFile.getName() + ".mztab");
                LOGGER.info("Parsing '{}', converting to mzTab file: '{}'",
                    inFile.getAbsolutePath(), tmpFile.getAbsolutePath());
                MzTabNonValidatingWriter w = new MzTabNonValidatingWriter();
                MzTab mzTab;
                try {
                    MzTabJsonReader.Result read = new MzTabJsonReader(createJsonMapper()).read(inFile);
                    // e.g. unknown keys (#284): reported with the messages of the parser
                    jsonMessages = read.messages();
                    mzTab = read.mzTab();
                } catch (IOException ex) {
                    // Do not continue: the JSON file itself is not mzTab and
                    // would only produce misleading validation errors.
                    LOGGER.error("Could not read '{}' as mzTab-M JSON: {}",
                        inFile.getAbsolutePath(), ex.getMessage() == null
                        ? ex.getClass().getSimpleName() : ex.getMessage());
                    return true;
                }
                if (mzTab == null) {
                    // e.g. the "null" that --toJson writes for a file it
                    // could not parse
                    LOGGER.error("Could not read '{}' as mzTab-M JSON: the file contains no mzTab-M object",
                        inFile.getAbsolutePath());
                    return true;
                }
                LOGGER.info("Writing JSON as mzTab to file: {}", tmpFile.
                    getAbsolutePath());
                w.write(tmpFile.toPath(), mzTab);
                inFile = tmpFile;
            }
            LOGGER.info("Beginning validation of mztab file: {}", inFile.
                getAbsolutePath());
            try {
                MzTabFileParser mzTabParser = new MzTabFileParser(inFile).inputMessages(jsonMessages);
                MZTabErrorList errorList = mzTabParser.parse(outFile, level);
                if (!errorList.isEmpty()) {
                    // the warnings and errors that fail the run
                    long nErrorsOrWarnings = strictness.failures(errorList);
                    errorsOrWarnings = nErrorsOrWarnings > 0;
                    //these are reported to std.err already.
                    String summary = "There were " + errorList.size() + " validation messages including " + nErrorsOrWarnings + " warnings or errors during validation of your file, please check the output for details!";
                    if (errorsOrWarnings) {
                        LOGGER.error(summary);
                    } else {
                        LOGGER.info(summary);
                    }
                } else {
                    LOGGER.info("There were 0 validation messages during validation of your file!");
                }
                if (errorList.isTruncated()) {
                    // every message the level lets in counts toward the maximum
                    LOGGER.error("Validation stopped after {} messages, the maximum: the rest of the file was not validated.",
                        errorList.getMaxErrorCount());
                    errorsOrWarnings = true;
                }
                LOGGER.info(value);
                if (toJson) {
                    errorsOrWarnings |= writeJson(new File(inFile.getName() + ".json"),
                        mzTabParser.getMZTabFile(), errorList);
                }
                // not ||: semantic validation also runs after structural warnings
                List<ValidationMessage> semanticMessages = new ArrayList<>();
                try {
                    errorsOrWarnings |= handleSemanticValidation(line,
                        checkSemanticOpt, inFile, outFile,
                        mzTabParser, level, semanticMessages);
                } catch (URISyntaxException | JAXBException | IOException | RuntimeException ex) {
                    // the model and the structural messages exist: still write the report below
                    LOGGER.error("Semantic validation failed with exception: ", ex);
                    errorsOrWarnings = true;
                }
                if (line.hasOption(HTML_OPT)) {
                    // written whatever the validation outcome; only a failure to write changes the result
                    try {
                        writeHtmlReport(inFile, line.getOptionValue(HTML_OPT), mzTabParser,
                            errorList, semanticMessages, plotlyMode);
                    } catch (IOException ioex) {
                        LOGGER.error("Caught exception while writing the HTML report for '"
                            + inFile.getAbsolutePath() + "'", ioex);
                        errorsOrWarnings = true;
                    }
                }
                if (line.hasOption(STRICT_OPT)) {
                    logStrictVerdict(errorList, semanticMessages, errorsOrWarnings);
                }
                LOGGER.info("Finished validation!");
            } catch(IOException | RuntimeException ex) {
                LOGGER.error("Validation of file '" + inFile.getAbsolutePath() + "' failed with exception: ", ex);
                return true;
            }
        }
        return errorsOrWarnings;
    }

    /**
     * Logs the outcome of a {@code --strict} run with the number of errors
     * and warnings of the structural and the semantic validation.
     *
     * @param structural the messages of the structural validation
     * @param semantic the messages of the semantic validation
     * @param failed whether the run failed
     */
    private static void logStrictVerdict(MZTabErrorList structural, List<ValidationMessage> semantic, boolean failed) {
        long errors = structural.getErrorList().stream()
            .filter(e -> e.getType().getLevel() == MZTabErrorType.Level.Error).count()
            + semantic.stream().filter(m -> ValidationStrictness.levelOf(m.getMessageType()) == MZTabErrorType.Level.Error).count();
        long warnings = structural.getErrorList().stream()
            .filter(e -> e.getType().getLevel() == MZTabErrorType.Level.Warn).count()
            + semantic.stream().filter(m -> ValidationStrictness.levelOf(m.getMessageType()) == MZTabErrorType.Level.Warn).count();
        String counts = plural(errors, "error") + " and " + plural(warnings, "warning");
        if (failed) {
            LOGGER.error("Strict validation failed: {}; with --{}, warnings fail the run as errors do.", counts, STRICT_OPT);
        } else {
            LOGGER.info("Strict validation passed: {}.", counts);
        }
    }

    private static String plural(long count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }

    /**
     * Creates the mapper used to read mzTab-M JSON. Unknown and ignored
     * properties do not stop reading; {@link MzTabJsonReader} reports the
     * unknown ones as Warn-1047.
     *
     * @return the object mapper
     */
    protected static ObjectMapper createJsonMapper() {
        return MzTabJsonReader.createMapper();
    }

    protected static boolean handleSemanticValidation(CommandLine line,
        String checkSemanticOpt, File inFile, PrintStream outFile,
        MzTabFileParser mzTabParser,
        MZTabErrorType.Level level,
        List<ValidationMessage> collected) throws JAXBException, MalformedURLException, URISyntaxException {
        boolean errorsOrWarnings = false;
        if (line.hasOption(checkSemanticOpt)) {
            String semValue = line.getOptionValue(
                checkSemanticOpt);
            URI mappingFile;
            if (semValue != null) {
//                if (!"mappingFile".equals(semValues[0])) {
//                    LOGGER.error("Please use the checkSemantic option as follows, if you want to supply a custom mapping file: '-checkSemantic mappingFile=<path/to/mappingfile.xml>'");
//                    return true;
//                }
                // read file from path
                File mapping = new File(semValue.trim()).getAbsoluteFile();
                if (!mapping.isFile() || !mapping.canRead()) {
                    LOGGER.error(
                        "Mapping file '{}' does not exist or is not readable; semantic validation was not run.",
                        mapping);
                    return true;
                }
                mappingFile = mapping.toURI();
            } else {
                LOGGER.info(
                    "Using default mapping file from classpath: /mappings/mzTab-M-mapping.xml");
                // read default file
                mappingFile = CvMappingValidator.class.getResource(
                    "/mappings/mzTab-M-mapping.xml").
                    toURI();
            }
            if (mzTabParser.getMZTabFile() == null) {
                LOGGER.error(
                    "Semantic validation was not run: the errors above prevent reading the file's content.");
                return true;
            }
            LOGGER.info(
                "Beginning semantic validation of mztab file: " + inFile.
                    getAbsolutePath() + " with mapping file: " + mappingFile.
                    toASCIIString());
            CvMappingValidator cvMappingValidator;
            try {
                cvMappingValidator = CvMappingValidator.of(mappingFile.toURL(),
                    true);
            } catch (JAXBException ex) {
                LOGGER.error(
                    "Mapping file '{}' is not a valid CV mapping file: {}",
                    mappingFile, rootCauseMessage(ex));
                return true;
            }
            List<ValidationMessage> allMessages;
            try {
                allMessages = cvMappingValidator.validate(mzTabParser.
                    getMZTabFile());
            } catch (RuntimeException ex) {
                LOGGER.error("Semantic validation was aborted: {}", ex.
                    getMessage(), ex);
                return true;
            }
            List<ValidationMessage> validationMessages = allMessages.
                stream().
                filter((message) ->
                {
                    switch (level) {
                        case Error:
                            return message.getMessageType() == ERROR;
                        case Warn:
                            return message.getMessageType() == ERROR || message.
                                getMessageType() == WARN;
                        case Info:
                            return true;
                    }
                    return false;
                }).
                collect(Collectors.toList());
            // lines for the output, the JSON and the HTML report
            resolveLines(validationMessages, mzTabParser);
            collected.addAll(validationMessages);
            // the warnings and errors that fail the run
            long nErrorsOrWarnings = strictness(line, level).failures(validationMessages);
            errorsOrWarnings = nErrorsOrWarnings > 0;
            if (outFile != null) {
                for (ValidationMessage message : validationMessages) {
                    outFile.println(describe(message));
                }
            } else {
                for (ValidationMessage message : validationMessages) {
                    LOGGER.error("{}", describe(message));
                }
            }
            if (!validationMessages.isEmpty()) {
                String summary = "There were " + validationMessages.size() + " validation messages including " + nErrorsOrWarnings + " warnings or errors during semantic validation of your file, please check the output for details!";
                if (errorsOrWarnings) {
                    LOGGER.error(summary);
                } else {
                    LOGGER.info(summary);
                }
            } else {
                LOGGER.info(
                    "No errors found for semantic validation on level " + level);
            }
        }
        return errorsOrWarnings;
    }

    /**
     * Gives semantic messages without a line the line of their location in
     * the file the parser read.
     *
     * @param messages the messages, changed in place
     * @param parser the parser of the file
     */
    static void resolveLines(List<ValidationMessage> messages, MzTabFileParser parser) {
        for (ValidationMessage message : messages) {
            if (message.getLineNumber() == null || message.getLineNumber() <= 0) {
                parser.lineOf(message.getLocation()).ifPresent(
                    line -> message.setLineNumber((long) line));
            }
        }
    }

    /**
     * A semantic message on one line, like the structural ones:
     * {@code [Warn-3005] line 12: message (rule id)}, with the location instead
     * of the line when there is none, and the suggestion on a second line.
     *
     * @param message the message
     * @return the text, without a final line separator
     */
    static String describe(ValidationMessage message) {
        String code = null;
        if (message.getCode() != null) {
            Matcher m = MESSAGE_CODE.matcher(message.getCode());
            if (m.find()) {
                code = m.group(1);
            }
        }
        if (code == null) {
            code = "[" + (message.getMessageType() == null ? "?"
                : message.getMessageType().name()) + "]";
        }
        String where = message.getLineNumber() != null && message.getLineNumber() > 0
            ? "line " + message.getLineNumber() : Locations.describe(message.getLocation());
        StringBuilder sb = new StringBuilder(code).append(' ').append(where).append(": ").
            append(message.getMessage());
        if (message.getRuleId() != null) {
            sb.append(" (rule ").append(message.getRuleId()).append(')');
        }
        if (message.getSuggestion() != null && !message.getSuggestion().isBlank()) {
            sb.append('\n').append("  ").append(message.getSuggestion());
        }
        return sb.toString();
    }

    /**
     * The default report location: the file name of the input with
     * {@code .html} appended, in the current directory (like --toJson).
     */
    protected static File defaultHtmlFile(File inFile) {
        return new File(inFile.getName() + ".html");
    }

    /**
     * Writes the HTML report: structural messages first, then the semantic
     * ones. A parser without a model gives a messages-only report.
     *
     * @param target the report file, or null for the default location
     * @throws IOException if the report cannot be written
     */
    protected static void writeHtmlReport(File inFile, String target, MzTabFileParser parser,
        MZTabErrorList structural, List<ValidationMessage> semantic, PlotlyMode mode) throws IOException {
        File reportFile = target == null || target.isBlank() ? defaultHtmlFile(inFile) : new File(target.trim());
        List<ValidationMessage> messages = new ArrayList<>(MZTabErrorList.convertToValidationMessages(structural));
        messages.addAll(semantic);
        LOGGER.info("Writing HTML report to {}", reportFile.getAbsolutePath());
        new MzTabHtmlWriter(HtmlReportOptions.defaults().withPlotly(mode).withSourceFileName(inFile.getName()))
            .write(parser.getMZTabFile(), messages, reportFile.toPath());
        LOGGER.info("Wrote HTML report ({}) to {}", humanReadableSize(reportFile.length()),
            reportFile.getAbsolutePath());
    }

    /**
     * Writes the model as JSON (--toJson), only if the structural validation
     * reported no error: after an error the model is missing or incomplete,
     * e.g. without the table that could not be read (#285). Warnings do not
     * stop it. An existing file is left as it is when nothing is written.
     *
     * @param jsonFile the JSON file
     * @param mzTab the model, null if the parser built none
     * @param errors the messages of the structural validation
     * @return true if no JSON was written
     */
    protected static boolean writeJson(File jsonFile, MzTab mzTab, MZTabErrorList errors) {
        if (mzTab == null || errors.hasErrors()) {
            LOGGER.error("Not writing JSON to '{}': the validation reported errors, so the model is incomplete."
                + " Fix the errors and run --toJson again.", jsonFile.getAbsolutePath());
            return true;
        }
        LOGGER.info("Writing mzTab object as json to {}", jsonFile.getAbsolutePath());
        try {
            // numbers without exponent, never "Infinity" (#384)
            MzTabJsonWriter.createMapper().writeValue(jsonFile, mzTab);
            return false;
        } catch (IOException | RuntimeException ex) {
            // never "null": some exceptions have no message
            LOGGER.error("Could not write JSON to '{}': {}", jsonFile.getAbsolutePath(),
                ex.getMessage() == null ? ex.getClass().getName() : ex.getMessage(), ex);
            return true;
        }
    }

    /**
     * A byte count in B, kB, MB or GB (powers of 1000), with one decimal
     * above bytes.
     */
    protected static String humanReadableSize(long bytes) {
        if (bytes < 1000) {
            return bytes + " B";
        }
        String[] units = {"kB", "MB", "GB"};
        double value = bytes;
        int unit = -1;
        do {
            value /= 1000;
            unit++;
        } while (value >= 999.95 && unit < units.length - 1);
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }

    /**
     * The message of the innermost cause, e.g. the missing file or the XML
     * error behind a JAXBException, whose own message is often null.
     */
    private static String rootCauseMessage(Throwable t) {
        Throwable cause = t;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause.getMessage() != null ? cause.getMessage() : cause.toString();
    }

}
