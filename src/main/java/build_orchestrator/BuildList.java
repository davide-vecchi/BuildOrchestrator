/**
 * Created by Davide on 2026-01-29 .
 */
package build_orchestrator;


import application.AAppContext;
import dmaven.MavenUtilities;
import dutil.exception.exceptions.ExternalValueException;
import dutil.exception.exceptions.InvalidExternalValueException;
import dutil.exception.exceptions.InvalidValueException;
import dutil.exception.exceptions.InternalErrorException;
import dutil.exception.exceptions.MissingExternalValueException;
import dutil.exception.exceptions.NonUniqueExternalValueException;
import dutil.string.TextUtilities;
import dutil.value_holder.TwoObjects;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.lang3.SystemUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dfile.file.FileUtilities.assertExistingPath;
import static dfile.file.FileUtilities.assertNonEmpty;
import static dfile.file.FileUtilities.calcPath;
import static dfile.file.FileUtilities.checkIsExistingFolder;
import static dfile.file.FileUtilities.getCanonicalPath;
import static dfile.file.FileUtilities.getCanonicalPathAsDescr;
import static dmaven.MavenUtilities.MVN_COMMAND_EXTENSIONS;
import static dmaven.MavenUtilities.MVN_COMMAND_NAME;
import static dmaven.MavenUtilities.isMvnCommand;
import static dutil.list.text.TextListUtilities.listToString;
import static dutil.number.NumberUtilities.ONE_i;
import static dutil.number.NumberUtilities.TWO_i;
import static dutil.number.NumberUtilities.ZERO_i;
import static dutil.number.NumberUtilities.assertPositive;
import static dutil.object.ObjectUtilities.assertTrue;
import static dutil.object.ObjectUtilities.defaultValue;
import static dutil.string.TextUtilities.DQChar;
import static dutil.string.TextUtilities.NL;
import static dutil.string.TextUtilities.NL2;
import static dutil.string.TextUtilities.NL2T2;
import static dutil.string.TextUtilities.SPACEChar;
import static dutil.string.TextUtilities.TAB;
import static dutil.string.TextUtilities.TAB2;
import static dutil.string.TextUtilities.assertNonBlank;
import static dutil.string.TextUtilities.assertNonBlankNorTrimmable;
import static dutil.string.TextUtilities.dq;
import static dutil.string.TextUtilities.isBlankOrTrimmable;
import static dutil.string.TextUtilities.parseNotWithinDelimiters;
import static dutil.string.TextUtilities.removeEndAll;
import static dutil.string.TextUtilities.surround;
import static java.lang.Boolean.FALSE;
import static java.lang.Boolean.TRUE;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isNotBlank;


// @formatter:off


/**
 * Represents a Build List, see for example {@code Build List BuildOrchestrator.TXT} which is the Build List to build
 * the BuildOrchestrator itself.
 */
class BuildList {
  
  
  /**
   * The string which, if it is the first occurrence of non-space chars in a line, indicates that the whole line must be
   * ignored (it's a comment).<br>Can be any length, doesn't need to be one char.
   */
  private static final String COMMENT_STARTER = "#";
  
  /**
   * The name of the Initialization Section in the Build List file (case-insensitive).
   */
  private static final String INIT_SECTION_NAME = "Initialization";
  
  /**
   * The name of the Options Section in the Build List file (case-insensitive).
   */
  private static final String OPTIONS_SECTION_NAME = "Options";
  
  /**
   * The name of the Modules Section in the Build List file (case-insensitive).
   */
  private static final String MODULES_SECTION_NAME = "Modules";
  
  /**
   * The string that starts any Section name.
   */
  private static final String SECTION_NAME_START = "[";
  
  /**
   * The string that ends any Section name.
   */
  private static final String SECTION_NAME_END = "]";
  
  /**
   * If the Build List file contains this line (case-insensitive) in the "Options" Section, {@link #doPause} will be {@link Boolean#FALSE
   * FALSE}, otherwise it will be {@link Boolean#TRUE TRUE}.
   */
  private static final String NO_PAUSE = "NoPause";
  
  /**
   * The marker that starts a reference, inside the "Modules" Section, to another Build List file (case-insensitive).<br>
   * The rest of the line is the referenced Build List's path, absolute or relative to the folder of the Build List file
   * containing the reference.<br><br>
   *
   * It is a reserved prefix: a module path or an artifact destination path cannot start with it.
   */
  private static final String BUILD_LIST_REFERENCE_MARKER = "BuildList:";
  
  /**
   * The lines in the <i>Initialization</i> Section of a Build List. Each line represents an <i>Initialization Command</i>.<br><br>{@code
   * null} means that that Section has not been encountered yet. If that Section exists and is empty, this list will be
   * empty.<br><br>
   * Initialization Commands are not commands to build a module, instead they are commands executed only once before
   * starting building the modules.
   */
  @Getter
  private List<String> initCommands;
  
  /**
   * Represents the Build List line (found in the <i>Options</i> Section) that determines whether after the build of
   * each module there will be a pause waiting for a key to be pressed. {@code null} means that that Section has not
   * been encountered yet.
   */
  @Getter
  private Boolean doPause;
  
  /**
   * The file this Build List was loaded from.
   */
  @Getter
  private File buildListFile;
  
  /**
   * Represents the Build list Section <i>Modules</i>. The elements of this list will be the {@link ModulesEntry
   * entries} - each one either a {@link ModuleBlock module block} or a {@link NestedBuildListEntry reference to another
   * Build List}, in the order they were written. {@code null} means that that Section has not been encountered yet.
   */
  @Getter
  private List<ModulesEntry> entries;
  
  /**
   * The flat execution plan of this Build List tree, built when this Build List is the root one: the {@link
   * InitCommandStep Initialization Commands} and the {@link ModuleStep module builds} in the order they must be
   * executed, with each nested Build List's commands placed at the point of its inclusion.<br><br>
   *
   * {@code null} for a nested Build List, whose plan is part of the root one.
   */
  @Getter
  private List<ExecutionStep> executionPlan;
  
  /**
   * The files of all the Build Lists included, directly or transitively, by this Build List, in inclusion order. Empty
   * when this Build List includes none.<br><br>
   *
   * {@code null} for a nested Build List, whose inclusions are part of the root list.
   */
  @Getter
  private List<File> includedBuildListFiles;
  
  
  /**
   * Protected constructor.
   */
  protected BuildList() {}
  
  
  /**
   * @param buildListFile The file containing the Build List.
   *
   * @return A new {@link BuildList} populated by reading the given {@code buildListFile}, with its {@link
   *         #executionPlan execution plan} and {@link #includedBuildListFiles included Build List files} built.
   */
  static @NotNull BuildList newBuildList(@NotNull File buildListFile, @NotNull AAppContext ac) {
    
    final BuildList result = loadBuildList(buildListFile, ac, List.of());
    
    // Expand the tree into a flat execution plan, so that each nested Build List's Initialization Commands are issued at
    // the point of its inclusion and each module knows which Build List it comes from :
    
    final List<ExecutionStep> executionPlan = new ArrayList<>();
    
    final List<File> includedBuildListFiles = new ArrayList<>();
    
    result.expand(executionPlan, includedBuildListFiles, null, true, ac);
    
    result.executionPlan =          executionPlan;
    
    result.includedBuildListFiles = includedBuildListFiles;
    
    return result;
  }
  
  
  /**
   * Reads and validates one Build List file, without expanding its nested Build Lists (that happens once, for the root
   * Build List, in {@link #newBuildList(File, AAppContext)}).
   *
   * @param buildListFile          The file containing the Build List.<br>
   *
   * @param ac                     The {@link AAppContext application context}.<br>
   *
   * @param ancestorCanonicalPaths The {@link #normalizePathForComparison(String) normalized} canonical paths of the
   *                               Build Lists that include this one, directly or transitively; used to detect cycles.
   *                               Empty for the root Build List.<br>
   *
   * @return A new {@link BuildList} populated by reading the given {@code buildListFile} and its nested Build Lists.
   */
  private static @NotNull BuildList loadBuildList(@NotNull File                  buildListFile
                                                , @NotNull AAppContext           ac
                                                , @NotNull List<String>          ancestorCanonicalPaths) {
                                                
    ac.outUser(NL2 + Instant.now().toString() + TAB + "Starting   loading of Build List from " + getCanonicalPathAsDescr(buildListFile) + " ...");
    
    final BuildList result = new BuildList();
    
    result.buildListFile = buildListFile;
    
    // Read the file content with line number tracking :
    
    final List<LineWithNumber> allLinesWithNumbers = readAllLinesWithNumbers(buildListFile);
    
    // The canonical paths of this Build List and of all its ancestors, for cycle detection :
    
    final List<String> inclusionChain = new ArrayList<>(ancestorCanonicalPaths);
    
    inclusionChain.add(normalizeCanonicalPathForComparison(getCanonicalPath(buildListFile.getPath())));
    
    // Phase 1: Split file into sections with line number tracking :
    
    final TwoObjects<Map<String, List<LineWithNumber>>
                   , List<LineWithNumber>> lines = extractSectionLines(buildListFile, allLinesWithNumbers);
                   
    final Map<String, List<LineWithNumber>> sectionLines =   lines.o1;
    
    final             List<LineWithNumber>  noSectionLines = lines.o2;
    
    // : Phase 1 complete - file split into sections :
    
    final String initSectionKey =    INIT_SECTION_NAME   .toUpperCase();
    
    final String optionsSectionKey = OPTIONS_SECTION_NAME.toUpperCase();
    
    final String modulesSectionKey = MODULES_SECTION_NAME.toUpperCase();
    
    // Validate we have all required sections :
    
    validateSections(buildListFile, sectionLines, initSectionKey, optionsSectionKey, modulesSectionKey);
    
    // Validate no content outside sections (except comments which were already filtered) :
    
    validateOutsideSections(buildListFile, noSectionLines);
    
    // Phase 2: Parse each section :
    
    // Parse Initialization section :
    
    result.initCommands = extractInitializationSection(sectionLines, initSectionKey);
    
    // Parse Options section :
    
    final TwoObjects<Boolean, Boolean> options = extractOptionsSection(buildListFile, sectionLines, optionsSectionKey);
    
    result.doPause = defaultValue(options.o1, TRUE);
    
    // Parse Modules section :
    
    result.entries = extractModulesSection(buildListFile, sectionLines, modulesSectionKey, inclusionChain, ac);
    
    // Validate at least one module or nested Build List exists :
    
    validateEntriesPresent(buildListFile, result.entries);
    
    // : Phase 2 complete - all sections parsed and validated.
    
    ac.outUser(NL + Instant.now().toString() + TAB + "Terminated loading of Build List from " + getCanonicalPathAsDescr(buildListFile) + ".");
    ac.outUser(NL + "The Build List is:" + NL2 + result);
    
    return result;
  }
  
  
  /**
   * Appends this Build List's steps to the given execution plan, in the order they must be executed: this Build List's
   * Initialization Commands, then its entries in file order, expanding each nested Build List at its inclusion point.
   *
   * @param plan                             The execution plan to append to.<br>
   *
   * @param includedBuildListFiles           The list of the files of the nested Build Lists met so far; each nested
   *                                         Build List's file is added when it is included.<br>
   *
   * @param noPauseSourceFromAncestors       The file of the first Build List, among this one's ancestors, that
   *                                         specifies {@value #NO_PAUSE}; {@code null} if none does.<br>
   *
   * @param isRoot                           Whether this is the root Build List. Modules of a non-root Build List are
   *                                         reported as coming from a nested list.<br>
   *
   * @param ac                               The {@link AAppContext application context}.
   */
  private void expand(@NotNull List<ExecutionStep> plan
                    , @NotNull List<File>           includedBuildListFiles
                    ,          File                 noPauseSourceFromAncestors
                    ,          boolean              isRoot
                    , @NotNull AAppContext          ac) {
                    
    final boolean thisSetsNoPause = Boolean.FALSE.equals(this.doPause);
    
    final File noPauseSource = noPauseSourceFromAncestors != null ? noPauseSourceFromAncestors
                                                                : (thisSetsNoPause ? this.buildListFile : null);
                                                                
    final boolean doPause = noPauseSource == null;
    
    for (final String initCommand : this.initCommands) {
      
      plan.add(new InitCommandStep(initCommand, this.buildListFile, doPause));
    }
    for (final ModulesEntry entry : this.entries) {
      
      if (entry instanceof ModuleBlock moduleBlock) {
        
        plan.add(new ModuleStep(moduleBlock, this.buildListFile, ! isRoot, doPause));
      }
      else if (entry instanceof NestedBuildListEntry nestedBuildListEntry) {
        
        // A nested Build List that specifies NoPause when an ancestor already does is redundant, not conflicting :
        
        if (Boolean.FALSE.equals(nestedBuildListEntry.buildList().doPause) && noPauseSource != null) {
          
          ac.warnUser(NL + "The Build List " + getCanonicalPathAsDescr(nestedBuildListEntry.resolvedBuildListFile())
                      + " specifies " + NO_PAUSE + ", but the Build List " + getCanonicalPathAsDescr(noPauseSource)
                      + " that includes it already does, so this setting has no effect.");
        }
        includedBuildListFiles.add(nestedBuildListEntry.resolvedBuildListFile());
        
        nestedBuildListEntry.buildList().expand(plan, includedBuildListFiles, noPauseSource, false, ac);
      }
    }
  }
  
  
  /**
   * Validate at least one module or nested Build List exists.
   *
   * @param buildListFile The file containing the Build List. Only for the error message.<br>
   *
   * @param entries The entries of the [Modules] section to validate.<br>
   *
   * @throws MissingExternalValueException If the given {@code entries} are empty.
   */
  private static void validateEntriesPresent(@NotNull File buildListFile, @NotNull List<ModulesEntry> entries) {
    
    if (entries.isEmpty()) {
      
      throw new MissingExternalValueException("No modules or nested Build Lists defined in [" + MODULES_SECTION_NAME
                                            + "] section of file " + getCanonicalPathAsDescr(buildListFile)
                                            + ". At least one module or nested Build List must be specified.");
    }
  }
  
  /**
   * Parses the Modules section.<br><br>
   *
   * Each entry is either a module block of 2 or 3 lines, or a reference to another Build List, written on one line as
   * {@code BuildList: <path>}; the two kinds may be mixed freely.
   *
   * @param buildListFile     The Build List file being parsed.<br>
   *
   * @param sectionLines      The Build List lines, grouped by (upper-cased) section name.<br>
   *
   * @param modulesSectionKey The upper-cased name of the [Modules] section.<br>
   *
   * @param inclusionChain    The {@link #normalizePathForComparison(String) normalized} canonical paths of this Build
   *                          List and of all its ancestors, used to detect cycles.<br>
   *
   * @param ac                The {@link AAppContext application context}, needed to load the nested Build Lists, which
   *                          are read and validated while parsing this section.<br>
   *
   * @return The entries of the Modules section, in file order.
   */
  private static List<ModulesEntry> extractModulesSection(@NotNull  File                             buildListFile
                                                        , @NotEmpty Map<String,List<LineWithNumber>> sectionLines
                                                        , @NotBlank String                           modulesSectionKey
                                                        , @NotEmpty List<String>                     inclusionChain
                                                        , @NotNull  AAppContext                      ac) {
                                                        
    final String buildListFileDescr = getCanonicalPathAsDescr(assertNonEmpty(buildListFile));
    
    final List<ModulesEntry> entries = new ArrayList<>();
    
    final List<LineWithNumber> rawModuleLines = sectionLines.get(modulesSectionKey);
    
    final Map<String, LineWithNumber> seenModulePaths   = new HashMap<>();
    
    final Map<String, LineWithNumber> seenBuildListPaths = new HashMap<>();
    
    int listIndex = ZERO_i;
    
    while (listIndex < rawModuleLines.size()) {
      
      final LineWithNumber entryLineWithNumber = rawModuleLines.get(listIndex);
      
      // Skip blank lines between entries :
      
      if (isBlank(entryLineWithNumber.line)) {
        
        listIndex++;
      }
      else if (isBuildListReference(entryLineWithNumber.line)) {
        
        // : The entry is a reference to another Build List, which occupies this line only.
        
        entries.add(parseNestedBuildListEntry(buildListFile, entryLineWithNumber, rawModuleLines, listIndex
                                             , seenBuildListPaths, inclusionChain, ac));
                                             
        listIndex++;
      }
      else {
        
        // : Start of a module block.
        
        // First line of block is module path :
        
        final String modulePath = entryLineWithNumber.line.stripTrailing();
        
        recordModulePath(seenModulePaths, modulePath, entryLineWithNumber, buildListFileDescr);
        
        // Look for second line (Maven command) :
        
        listIndex++;
        
        if (listIndex >= rawModuleLines.size()) {
          
          // : The current line is the last one.
          
          throw new MissingExternalValueException("Incomplete module block in file " + buildListFileDescr + ". Module path at line " + entryLineWithNumber.number + " has no corresponding Maven command.");
        }
        final LineWithNumber commandLineWithNumber = rawModuleLines.get(listIndex);
        
        final String mavenCommand = validateMavenCommand(commandLineWithNumber, entryLineWithNumber, buildListFileDescr);
        
        // Look for 3rd line (artifact destination path, optional) :
        
        String artifactDestPath = null;
        
        listIndex++;
        
        if (listIndex < rawModuleLines.size()) {
          
          // : The current line is not the last one.
          
          final LineWithNumber possibleArtifactPathLineWithNumber = rawModuleLines.get(listIndex);
          
          assertNonBlank(possibleArtifactPathLineWithNumber.line);
          
          assertTrue(possibleArtifactPathLineWithNumber.number >= commandLineWithNumber.number);
          
          if (possibleArtifactPathLineWithNumber.number == commandLineWithNumber.number + ONE_i) {
            
            // A reference is a one-line entry of its own, so it cannot be read as this module's destination :
            
            assertNotBuildListReference(possibleArtifactPathLineWithNumber, buildListFileDescr);
            
            // : The current block does contain the artifact path, which is the current line :
            
            artifactDestPath = validateArtifactPath(possibleArtifactPathLineWithNumber, buildListFileDescr);
            
            listIndex++;
          }
        }
        // Create module block :
        
        entries.add(new ModuleBlock(modulePath, mavenCommand, artifactDestPath));
      }
    }
    return entries;
  }
  
  
  /**
   * Reads and validates the nested Build List referenced by the given line, and loads it.
   *
   * @param includingBuildListFile  The Build List file containing the reference.<br>
   *
   * @param referenceLineWithNumber The {@link LineWithNumber line} containing the reference.<br>
   *
   * @param rawModuleLines          The lines of the [Modules] section being parsed, in file order.<br>
   *
   * @param referenceLineIndex      The index of the given reference line in {@code rawModuleLines}.<br>
   *
   * @param seenBuildListPaths      The references already met in this file, keyed by their {@link
   *                                #normalizePathForComparison(String) normalized} canonical path.<br>
   *
   * @param inclusionChain          The {@link #normalizePathForComparison(String) normalized} canonical paths of this
   *                                Build List and of all its ancestors.<br>
   *
   * @param ac                      The {@link AAppContext application context}.<br>
   *
   * @return The {@link NestedBuildListEntry}, with the referenced Build List already loaded and validated.<br>
   *
   * @throws MissingExternalValueException If the referenced file does not exist.<br>
   *
   * @throws InvalidExternalValueException If the reference is invalid, or would close a cycle, or the referenced file
   *                                       is not a valid Build List.<br>
   *
   * @throws NonUniqueExternalValueException If the same Build List is referenced more than once in this file.
   */
  private static NestedBuildListEntry parseNestedBuildListEntry(@NotNull  File                  includingBuildListFile
                                                              , @NotNull  LineWithNumber        referenceLineWithNumber
                                                              , @NotEmpty List<LineWithNumber>  rawModuleLines
                                                              ,           int                   referenceLineIndex
                                                              , @NotNull  Map<String
                                                                          , LineWithNumber>     seenBuildListPaths
                                                              , @NotEmpty List<String>          inclusionChain
                                                              , @NotNull  AAppContext           ac) {
                                                              
    final String referenceDescr = getCanonicalPathAsDescr(includingBuildListFile) + ":" + referenceLineWithNumber.number;
    
    final String rawPath = referenceLineWithNumber.line.trim().substring(BUILD_LIST_REFERENCE_MARKER.length()).trim();
    
    if (isBlankOrTrimmable(rawPath)) {
      
      throw new InvalidExternalValueException(referenceDescr + " : the " + BUILD_LIST_REFERENCE_MARKER
                                            + " reference has no path. Write the referenced Build List's file path after the marker.");
    }
    // A reference is a one-line entry of its own, so the next entry must be separated from it by an empty line; without
    // it, the line after it would be ambiguous (a module path, or another reference) :
    
    if (referenceLineIndex + ONE_i < rawModuleLines.size()
        && rawModuleLines.get(referenceLineIndex + ONE_i).number == referenceLineWithNumber.number + ONE_i) {
        
      throw new InvalidExternalValueException(referenceDescr + " : the " + BUILD_LIST_REFERENCE_MARKER
                                            + " reference must be separated from the next entry by an empty line.");
    }
    final File referencedBuildListFile = resolveBuildListReference(includingBuildListFile, rawPath);
    
    // Assert existence with this reference's position as prefix, so a missing file stays a MissingExternalValueException :
    
    assertExistingPath(referencedBuildListFile.getPath(), FALSE, referenceDescr);
    
    final String normalizedPath = normalizePathForComparison(referencedBuildListFile.getPath());
    
    final LineWithNumber previousReferenceLineWithNumber = seenBuildListPaths.get(normalizedPath);
    
    if (previousReferenceLineWithNumber != null) {
      
      throw new NonUniqueExternalValueException("Duplicate Build List reference " + dq(rawPath) + " at " + referenceDescr
                                              + " : it resolves to the same Build List as the reference at line "
                                              + previousReferenceLineWithNumber.number + " of the same file (both resolve to "
                                              + dq(getCanonicalPath(referencedBuildListFile.getPath()))
                                              + "). Each Build List can be referenced only once in a Build List file.");
    }
    if (inclusionChain.contains(normalizedPath)) {
      
      throw new InvalidExternalValueException("Cycle detected at " + referenceDescr + " : the Build List "
                                            + dq(getCanonicalPath(referencedBuildListFile.getPath()))
                                            + " includes, directly or transitively, the Build List that is loading it, so the"
                                            + " inclusion would never end. Remove one of the references.");
    }
    seenBuildListPaths.put(normalizedPath, referenceLineWithNumber);
    
    final BuildList nestedBuildList;
    
    try {
      
      nestedBuildList = loadBuildList(referencedBuildListFile, ac, inclusionChain);
    }
    catch (InvalidValueException e) {
      
      // Keep the exception type, but prepend this reference's position, so the message carries the inclusion chain :
      
      throw prefixNestedBuildListError(referenceDescr, e);
    }
    return new NestedBuildListEntry(rawPath, referencedBuildListFile, nestedBuildList, referenceLineWithNumber.number);
  }
  
  
  /**
   * @param path The path of the referenced Build List file, as written in a {@code BuildList: <path>} reference.<br>
   *
   * @param includingBuildListFile The Build List file containing the reference; a relative {@code path} is resolved
   *                               against its folder.<br>
   *
   * @return The {@link File} of the referenced Build List: the given {@code path} when absolute, otherwise
   *         {@code path} resolved against the folder of {@code includingBuildListFile}.
   */
  private static File resolveBuildListReference(@NotNull File includingBuildListFile, @NotBlank String path) {
    
    final File result;
    
    if (new File(path).isAbsolute()) {
      
      result = new File(path);
    }
    else {
      
      final File includingFolder = new File(getCanonicalPath(includingBuildListFile.getPath())).getParentFile();
      
      result = new File(calcPath(includingFolder.getPath(), path));
    }
    return result;
  }
  
  
  /**
   * Returns an exception of the same type as the given one, whose message is prefixed with the position of the
   * reference that led to it, so that the message carries the inclusion chain (e.g. {@code parent.TXT:12 -> <problem>}).
   *
   * @param chainPrefix The position of the reference to prepend, in the {@code <file>:<line>} form.<br>
   *
   * @param cause       The exception raised while loading the nested Build List.<br>
   *
   * @return A new exception of the same type as {@code cause}, with the prefixed message and {@code cause} as its cause.
   */
  private static InvalidValueException prefixNestedBuildListError(@NotBlank String chainPrefix
                                                                , @NotNull InvalidValueException cause) {
                                                                
    final String msg = chainPrefix + " -> " + cause.getMessage();
    
    final InvalidValueException result;
    
    if (cause instanceof NonUniqueExternalValueException) {
      
      result = new NonUniqueExternalValueException(msg, cause);
    }
    else if (cause instanceof MissingExternalValueException) {
      
      result = new MissingExternalValueException(msg, cause);
    }
    else if (cause instanceof InvalidExternalValueException) {
      
      result = new InvalidExternalValueException(msg, cause);
    }
    else if (cause instanceof ExternalValueException) {
      
      result = new ExternalValueException(msg, cause);
    }
    else {
      
      result = new InvalidValueException(msg, cause);
    }
    return result;
  }
  
  
  /**
   * @param line The line to verify.<br>
   *
   * @return Whether the given line is a reference to another Build List, that is whether it starts - ignoring leading
   *         spaces and case - with {@value #BUILD_LIST_REFERENCE_MARKER}.
   */
  private static boolean isBuildListReference(@NotNull String line) {
    
    return Strings.CI.startsWith(line.trim(), BUILD_LIST_REFERENCE_MARKER);
  }
  
  
  /**
   * Throws if the given line is a reference to another Build List.
   *
   * @param lineWithNumber The line to verify. Only for the error message.<br>
   *
   * @param buildListFileDescr Description of the path of the {@link BuildList} file. Only for the error message.<br>
   *
   * @throws InvalidExternalValueException If the given line is a reference to another Build List.
   */
  private static void assertNotBuildListReference(@NotNull LineWithNumber lineWithNumber
                                                , @NotNull String         buildListFileDescr) {
                                                
    if (isBuildListReference(lineWithNumber.line)) {
      
      throw new InvalidExternalValueException("Line " + lineWithNumber.number + " of " + buildListFileDescr + " : a "
                                            + BUILD_LIST_REFERENCE_MARKER + " reference cannot be a module's artifact destination"
                                            + " path; it must be an entry of its own, separated from the previous module block"
                                            + " by an empty line.");
    }
  }
  
  /**
   * Throws if the given {@link LineWithNumber#line artifact path} exists but is not a folder.
   *
   * @param artifactPathLineWithNumber The {@link LineWithNumber} containing the {@link LineWithNumber#line line} that
   *                                   represents the artifact destination path.<br>
   *
   * @param buildListFileDescr Description of the path of the {@link BuildList} file. Only for the error message.
   *
   * @return The given {@link LineWithNumber#line artifact path}.
   *
   * @throws InvalidExternalValueException If the given artifact path exists but is not a folder.
   */
  private static String validateArtifactPath(@NotNull LineWithNumber artifactPathLineWithNumber
                                                    , String         buildListFileDescr) {
                                                    
    final String artifactPath = artifactPathLineWithNumber.line;
    
    // The destination folder is created at deployment time if it does not exist, so a non-existent path is allowed :
    
    if (new File(artifactPath).exists()) {
      
      // : The path exists, so it must be a folder :
      
      final String ko = checkIsExistingFolder(artifactPath);
      
      if (ko != null) {
        
        throw new InvalidExternalValueException("Invalid artifact destination path specified in line " + artifactPathLineWithNumber.line + " of file " + buildListFileDescr + ":" + NL + ko);
      }
    }
    return artifactPath;
  }
  
  /**
   * Validates the given module path and records it in the given map, so that a later path resolving to the same
   * folder can be rejected as a duplicate.
   *
   * @param modulePaths The map of the module paths already recorded, keyed by their {@link
   *                    #normalizePathForComparison(String) normalized} form.<br>
   *
   * @param modulePath The module path to validate and record. Must match an existing folder.<br>
   *
   * @param pathLineWithNumber The {@link LineWithNumber} containing the given {@code modulePath}.<br>
   *
   * @param buildListFileDescr Description of the path of the {@link BuildList} file. Only for the error message.<br>
   *
   * @throws MissingExternalValueException If the given {@code modulePath} is {@link TextUtilities#isBlankOrTrimmable
   *                                       blank or trimmable} or does not exist.<br>
   *
   * @throws InvalidExternalValueException If the given {@code modulePath} represents an existing file instead of a
   *                                       folder.<br>
   *
   * @throws NonUniqueExternalValueException If the given {@code modulePath} resolves to the same folder as a path
   *                                         already recorded.
   */
  private static void recordModulePath(@NotNull  Map<String, LineWithNumber> modulePaths
                                     , @NotBlank String                      modulePath
                                     , @NotNull  LineWithNumber               pathLineWithNumber
                                     , @NotNull  String                       buildListFileDescr) {
                                     
    if (isBlankOrTrimmable(modulePath)) {
      
      throw new MissingExternalValueException("Empty module path at line " + pathLineWithNumber.number
                                            + " in section " + surround(MODULES_SECTION_NAME, SECTION_NAME_START, SECTION_NAME_END
                                            + " of file " + buildListFileDescr) + " !!!");
    }
    assertPositive(pathLineWithNumber.number);
    
    // Assert existence here so that a missing folder stays a MissingExternalValueException (as ModuleBlock
    // reports it) instead of the UncheckedIOException that canonicalization could raise :
    
    assertExistingPath(modulePath, TRUE);
    
    final String normalizedPath = normalizePathForComparison(modulePath);
    
    final LineWithNumber firstLineWithNumber = modulePaths.get(normalizedPath);
    
    if (firstLineWithNumber != null) {
      
      throw new NonUniqueExternalValueException("Duplicate module path " + dq(modulePath) + " at line "
                                              + pathLineWithNumber.number + " : it resolves to the same folder as the "
                                              + "module path at line " + firstLineWithNumber.number + " in section "
                                              + surround(MODULES_SECTION_NAME, SECTION_NAME_START, SECTION_NAME_END
                                              + " of file " + buildListFileDescr) + " (both resolve to "
                                              + dq(getCanonicalPath(modulePath)) + "). Each module must have a unique path.");
    }
    modulePaths.put(normalizedPath, pathLineWithNumber);
  }
  
  /**
   * Throws if the given Maven command is not a valid command to invoke Maven.
   *
   * @param commandLineWithNumber The {@link LineWithNumber} containing the {@link LineWithNumber#line Maven command
   *                              line} to validate.<br>
   *
   * @param pathLineWithNumber The {@link LineWithNumber} of the module path the given Maven command is for. Only for
   *                           the error message.<br>
   *
   * @param buildListFileDescr Description of the path of the {@link BuildList} file. Only for the error message.
   *
   * @return The given {@link LineWithNumber#line Maven command}.
   *
   * @throws InvalidExternalValueException <ul><li>If the given Maven command is {@link TextUtilities#isBlankOrTrimmable
   *                                               blank or trimmable}.</li>
   *                                           <li>If the first word of the given Maven command does not name Maven's
   *                                               launcher (see {@link MavenUtilities#isMvnCommand(String)}).</li></ul>
   */
  private static String validateMavenCommand(@NotNull LineWithNumber commandLineWithNumber
                                           , @NotNull LineWithNumber pathLineWithNumber,   String buildListFileDescr) {
                                           
    final String mavenCommand = commandLineWithNumber.line;
    
    if (isBlankOrTrimmable(mavenCommand)) {
      
      throw new InvalidExternalValueException("Invalid Maven command :"        + NL2T2 + dq(mavenCommand) + NL2
                                            + "in "                            + buildListFileDescr + "," + NL
                                            + "at line "                       + commandLineWithNumber.number
                                            + ", for the module path at line " + pathLineWithNumber.number + " ." + NL2
                                            + "Module blocks must be exactly 2 or 3 consecutive non‑empty, non-comment lines," + NL
                                            + "and none of these lines can start or end with spaces like in this case.");
    }
    final String commandName = parseNotWithinDelimiters(mavenCommand, SPACEChar, DQChar).getFirst();
    
    if (! isMvnCommand(commandName)) {
      
      throw new InvalidExternalValueException("Line " + commandLineWithNumber.number + " of " + buildListFileDescr + " :" + NL
                                            + "ERROR: Maven command" + NL + mavenCommand + NL
                                            + "does not name Maven's launcher, whose file name is " + dq(MVN_COMMAND_NAME)
                                            + " or " + dq(MVN_COMMAND_NAME) + " followed by one of " + MVN_COMMAND_EXTENSIONS
                                            + "; a quoted path to it is accepted too (case-insensitive).");
    }
    return mavenCommand;
  }
  
  /**
   * Parse Options section.
   *
   * @param buildListFile
   * @param sectionLines
   * @param optionsSectionKey
   *
   * @return <ul><li>In {@link TwoObjects#o1 o1} {@link Boolean#FALSE FALSE} if the option {@value #NO_PAUSE} is found
   *                 in the [Options] section, otherwise {@code null}.</li>
   *                 <li>In {@link TwoObjects#o2 o2} {@code null} (it was used for the now removed DoTests, I left it
   *                 for future use).</li></ul>
   */
  private static @NotNull TwoObjects<Boolean, Boolean> extractOptionsSection(
                                                                   @NotNull  File                      buildListFile
                                                                 , @NotEmpty Map<String
                                                                               , List<LineWithNumber>> sectionLines
                                                                 , @NotBlank String                    optionsSectionKey) {
    Boolean doPause = null;
    
    final List<LineWithNumber> rawOptionsLines = sectionLines.get(optionsSectionKey);
    
    for (final LineWithNumber lineWithNumber : rawOptionsLines) {
      
      final String trimmed = assertNonBlank(lineWithNumber.line).trim();
      
      if (trimmed.equalsIgnoreCase(NO_PAUSE)) {
        
        doPause = FALSE;
      }
      else {
        
        throw new InvalidExternalValueException("Invalid option '" + trimmed + "' at line " + lineWithNumber.number
                                              + " in section [" + OPTIONS_SECTION_NAME + "] of " + getCanonicalPathAsDescr(buildListFile)
                                              + ". Valid options are: " + NO_PAUSE);
      }
    }
    return new TwoObjects<>(doPause, null);
  }
  
  /**
   * Parses the [Initialization] section, returning its commands as a list.
   *
   * @param sectionLines The Build List lines, grouped by (upper-cased) section name.<br>
   *
   * @param initSectionKey The upper-cased name of the [Initialization] section.
   *
   * @return The Initialization commands, in file order; each is asserted non-blank and has its trailing whitespace
   *         stripped.
   */
  private static @NotNull List<String> extractInitializationSection(
                                                              @NotEmpty Map<String, List<LineWithNumber>> sectionLines
                                                            , @NotEmpty String                            initSectionKey) {
    final List<String> result = new ArrayList<>();
    
    final List<LineWithNumber> rawInitLines = sectionLines.get(initSectionKey);
    
    for (final LineWithNumber lineWithNumber : rawInitLines) {
      
      result.add(assertNonBlank(lineWithNumber.line).stripTrailing());
    }
    return result;
  }
  
  /**
   * Validate no content outside sections (except comments which were already filtered).
   *
   * @param buildListFile
   * @param noSectionLines
   */
  private static void validateOutsideSections(@NotNull  File                 buildListFile
                                            , @NotEmpty List<LineWithNumber> noSectionLines) {
    if (! noSectionLines.isEmpty()) {
      
      // Filter out empty lines that might be before first section :
      
      final boolean hasNonEmptyContent = noSectionLines
                                                    .stream()
                                                    .anyMatch(lwn -> ! lwn.line.trim().isEmpty());
      if (hasNonEmptyContent) {
        
        throw new InvalidExternalValueException("Content found outside of sections in file " + getCanonicalPathAsDescr(buildListFile) + ". All content must be inside "
                                              + surround(INIT_SECTION_NAME,    SECTION_NAME_START, SECTION_NAME_END) + ", "
                                              + surround(OPTIONS_SECTION_NAME, SECTION_NAME_START, SECTION_NAME_END) + ", or "
                                              + surround(MODULES_SECTION_NAME, SECTION_NAME_START, SECTION_NAME_END) + " sections.");
      }
    }
  }
  
  /**
   *
   * @param buildListFile
   * @param sectionLines
   * @param initSectionKey
   * @param optionsSectionKey
   * @param modulesSectionKey
   */
  private static void validateSections(@NotNull  File                              buildListFile
                                     , @NotEmpty Map<String, List<LineWithNumber>> sectionLines
                                     , @NotEmpty String                            initSectionKey
                                     , @NotBlank String                            optionsSectionKey
                                     , @NotBlank String                            modulesSectionKey) {
                                     
    final int numExpectedSections = 3;
    
    if (sectionLines.size() != numExpectedSections) {
      
      throw new InvalidValueException(numExpectedSections + " sections were expected in " + getCanonicalPathAsDescr(buildListFile) + "," + NL + "but " + sectionLines.size() + " sections were found.");
    }
    if (! sectionLines.containsKey(initSectionKey)) {
      
      throw new MissingExternalValueException("Missing required section " + surround(INIT_SECTION_NAME, SECTION_NAME_START, SECTION_NAME_END)
                                            + " in " + getCanonicalPathAsDescr(buildListFile));
    }
    if (! sectionLines.containsKey(optionsSectionKey)) {
      
      throw new MissingExternalValueException("Missing required section " + surround(OPTIONS_SECTION_NAME, SECTION_NAME_START, SECTION_NAME_END)
                                            + " in " + getCanonicalPathAsDescr(buildListFile));
    }
    if (! sectionLines.containsKey(modulesSectionKey)) {
      
      throw new MissingExternalValueException("Missing required section " + surround(MODULES_SECTION_NAME, SECTION_NAME_START, SECTION_NAME_END)
                                            + " in " + getCanonicalPathAsDescr(buildListFile));
    }
  }
  
  
  /**
   * Splits file into sections with line number tracking.
   *
   * @param buildListFile
   * @param allLinesWithNumbers
   *
   * @return TODO @@@@@ COMMENT
   */
  private static TwoObjects<Map<String, List<LineWithNumber>>
                          , List<LineWithNumber>> extractSectionLines(@NotNull  File                 buildListFile
                                                                    , @NotEmpty List<LineWithNumber> allLinesWithNumbers) {
                                                                    
    final Map<String, List<LineWithNumber>> sectionLines = HashMap.newHashMap(3);
    
    String currentSection = null;
    
    final List<LineWithNumber> noSectionLines = new ArrayList<>();
    
    for (final LineWithNumber lineWithNumber : allLinesWithNumbers) {
      
      final String rawLine = lineWithNumber.line;
      
      final String trimmedLine = rawLine.trim();
      
      final int lineNumber = lineWithNumber.number;
      
      // Skip comments :
      
      if (! trimmedLine.startsWith(COMMENT_STARTER)) {
        
        // : Not a comment line.
        
        // Check for empty line :
        
        if (trimmedLine.isEmpty()) {
          
          // : Empty line - keep if we're in a section (for module block separation) :
          
          if (currentSection != null) {
            
            sectionLines.get(currentSection).add(lineWithNumber);
          }
          else {
            
            noSectionLines.add(lineWithNumber);
          }
        }
        // Check for section header :
        
        else if (trimmedLine.startsWith(SECTION_NAME_START) && trimmedLine.endsWith(SECTION_NAME_END)) {
          
          final String sectionName = trimmedLine.substring(1, trimmedLine.length() - 1).trim();
          
          // Validate section name :
          
          if (   sectionName.equalsIgnoreCase(INIT_SECTION_NAME)
              || sectionName.equalsIgnoreCase(OPTIONS_SECTION_NAME)
              || sectionName.equalsIgnoreCase(MODULES_SECTION_NAME)) {
              
            currentSection = sectionName.toUpperCase();
            
            sectionLines.putIfAbsent(currentSection, new ArrayList<>());
          }
          else {
            
            throw new InvalidExternalValueException("Invalid section name '" + sectionName + "' at line " + lineNumber
                                                    + " in file " + getCanonicalPathAsDescr(buildListFile)
                                                    + ". Valid sections are: [" + INIT_SECTION_NAME + "], ["
                                                    + OPTIONS_SECTION_NAME + "], [" + MODULES_SECTION_NAME + "].");
          }
        }
        else {
          
          // : Regular content line :
          
          if (currentSection != null) {
            
            sectionLines.get(currentSection).add(lineWithNumber);
          }
          else {
            
            noSectionLines.add(lineWithNumber);
          }
        }
      }
    }
    return new TwoObjects<>(sectionLines, noSectionLines);
  }
  
  
  /**
   * Reads the file content with line number tracking. Skips {@link StringUtils#isBlank blank} lines.
   *
   * @param buildListFile The file containing the Build List.
   *
   * @return List of the lines read, with their position.
   */
  private static List<LineWithNumber> readAllLinesWithNumbers(@NotNull File buildListFile) {
    
    final List<LineWithNumber> result = new ArrayList<>();
    
    assertExistingPath(buildListFile.getAbsolutePath(), FALSE);
    
    final List<String> rawLines;
    
    try {
      
      rawLines = FileUtils.readLines(buildListFile, Charset.defaultCharset());
    }
    catch (IOException e) {
      
      throw new InvalidExternalValueException("Cannot read Build List file " + getCanonicalPathAsDescr(buildListFile) + " :" + NL + e.getMessage() + " .");
    }
    String rawLine;
    
    for (int i = ZERO_i; i < rawLines.size(); i++) {
      
      rawLine = rawLines.get(i);
      
      if (isNotBlank(rawLine)) {
      
        result.add(new LineWithNumber(rawLine, i + ONE_i));
      }
    }
    return result;
  }
  
  /**
   * Normalizes a module path for duplicate detection: its
   * {@link dfile.file.FileUtilities#getCanonicalPath(String) canonical} form, lower-cased on Windows, where the file
   * system is case-insensitive.<br><br>
   *
   * Canonicalization makes different spellings of the same folder compare equal: {@code .} and {@code ..} segments, a
   * trailing separator, mixed separators, and a junction or symbolic-link alias all resolve to one path.
   *
   * @param path The path to normalize. Must be non-blank; callers normally assert that it exists.<br>
   *
   * @return The path to use as a key when comparing module paths.
   */
  private static String normalizePathForComparison(@NotBlank String path) {
    
    assertNonBlank(path);
    
    return normalizeCanonicalPathForComparison(getCanonicalPath(path));
  }
  
  
  /**
   * Normalizes an already {@link dfile.file.FileUtilities#getCanonicalPath(String) canonical} path for comparison:
   * lower-cased on Windows, where the file system is case-insensitive, unchanged elsewhere.
   *
   * @param canonicalPath The canonical path to normalize. Must be non-blank.<br>
   *
   * @return The path to use as a key when comparing paths.
   */
  private static String normalizeCanonicalPathForComparison(@NotBlank String canonicalPath) {
    
    assertNonBlank(canonicalPath);
    
    final String result;
    
    if (SystemUtils.IS_OS_WINDOWS) {
      
      // : Windows: case-insensitive file system :
      
      result = canonicalPath.toLowerCase();
    }
    else {
      
      // : Unix/Linux/macOS: case-sensitive file system :
      
      result = canonicalPath;
    }
    return result;
  }
  
  
  /**
   * Helper record to track original line numbers through parsing phases.
   */
  private record LineWithNumber(String line, int number) {}
  
  
  /**
   * Represents one Build List's block of lines, which describe one module to build.
   *
   * @param modulePath Path of main folder of the source of the module to build (where the pom.xml of that module is).<br>
   *                   With or without the ending [back]slash.<br>
   *
   * @param mvnCommand Whole Maven-invoking command. May include any args; they will be passed to this Maven command as
   *                   they are.<br>
   *
   * @param executableDestPath Path of the folder where the built <i>executable</i> artifact must be deployed, or {@code
   *                           null} if the artifact must not be moved after being built.<br>With or without the ending
   *                           [back]slash.
   */
  record ModuleBlock(@NotNull String modulePath, @NotBlank String mvnCommand, String executableDestPath)
                                                                    implements ModulesEntry {
                                                                    
                                                                    
    /**
     * Constructor.
     *
     * @param modulePath {@link #modulePath}. Must match an existing folder.<br>
     *
     * @param mvnCommand {@link #mvnCommand}.<br>
     *
     * @param executableDestPath {@link #executableDestPath}. Must be {@code null}, or match an existing folder, or be a
     *                           non-existing path (which will be created at deployment time).<br>
     *
     * @throws MissingExternalValueException – If the given {@code modulePath} doesn't exist on the filesystem.<br>
     *
     * @throws InvalidExternalValueException – If the given {@code modulePath}, or an existing {@code executableDestPath},
     *                                       represents an existing file instead of a folder.<br>
     *
     * @throws InvalidValueException If the given {@code mvnCommand} is not valid.
     */
    ModuleBlock(String modulePath, String mvnCommand, String executableDestPath) {
      
      this.modulePath = assertExistingPath(modulePath, TRUE);
      
      this.mvnCommand = assertNonBlankNorTrimmable(mvnCommand);
      
      // The executable destination folder is created at deployment time if it does not exist, so a non-existent path
      // is allowed here; if it does exist, though, it must be a folder :
      
      this.executableDestPath = executableDestPath != null && new File(executableDestPath).exists()
                                ? assertExistingPath(executableDestPath, TRUE)
                                : executableDestPath;
    }
    
  }
  
  
  /**
   * An entry of the [Modules] Section: either a {@link ModuleBlock module block} or a {@link NestedBuildListEntry
   * reference to another Build List}, in the order they were written, so the two kinds can be mixed freely.
   */
  sealed interface ModulesEntry permits ModuleBlock, NestedBuildListEntry {}
  
  
  /**
   * A reference, inside a Build List's [Modules] Section, to another Build List, which is expanded in place: its modules
   * are built at the point of the reference, after issuing its Initialization Commands.
   *
   * @param buildListFile The path of the referenced Build List as written in the reference line, so that a Build List's
   *                      textual representation does not depend on the machine it is loaded on. Relative to the folder
   *                      of the including Build List.<br>
   *
   * @param resolvedBuildListFile The referenced Build List file, with the given {@link #buildListFile path} resolved
   *                              against the folder of the including Build List when it is not absolute.<br>
   *
   * @param buildList The referenced Build List, already loaded and validated.<br>
   *
   * @param lineNumber The number of the line, in the including Build List file, containing the reference.
   */
  record NestedBuildListEntry(@NotBlank String   buildListFile
                            , @NotNull  File     resolvedBuildListFile
                            , @NotNull  BuildList buildList
                            ,           int       lineNumber) implements ModulesEntry {}
                            
                            
  /**
   * One step of a Build List tree's {@link #executionPlan execution plan}: either an {@link InitCommandStep
   * Initialization Command} to issue or a {@link ModuleStep module to build}.
   */
  sealed interface ExecutionStep permits InitCommandStep, ModuleStep {}
  
  
  /**
   * An Initialization Command to issue at its position in the {@link #executionPlan execution plan}: those of the root
   * Build List come first, and those of a nested Build List come right before its first module.
   *
   * @param command The command line to issue.<br>
   *
   * @param sourceBuildListFile The Build List file the command comes from.<br>
   *
   * @param doPause Whether to pause after issuing the command.
   */
  record InitCommandStep(@NotBlank String command, @NotNull File sourceBuildListFile, boolean doPause)
                                                                                    implements ExecutionStep {}
                                                                                    
                                                                                    
  /**
   * A module to build at its position in the {@link #executionPlan execution plan}.
   *
   * @param moduleBlock The {@link ModuleBlock} describing the module to build and how.<br>
   *
   * @param sourceBuildListFile The Build List file the module block comes from.<br>
   *
   * @param fromNestedBuildList Whether {@link #sourceBuildListFile} is a nested Build List rather than the root one, so
   *                            that run messages name the source list only when it is not the root one.<br>
   *
   * @param doPause Whether to pause after building the module: it is {@code false} if any Build List in the module's
   *                inclusion chain (its own included) specifies {@code NoPause}.
   */
  record ModuleStep(@NotNull ModuleBlock moduleBlock, @NotNull File sourceBuildListFile, boolean fromNestedBuildList
                  , boolean doPause                                                                       )
                                                                                    implements ExecutionStep {}
                                                                                    
                                                                                    
  /**
   * @return The textual representation of this Build List at nesting level 0, followed by a line separator.
   */
  @Override
  public String toString() {
    
    return toString(ZERO_i) + NL;
  }
  
  
  /**
   * @param level The nesting level of this Build List in the tree of Build Lists: the fields of this Build List are
   *              indented one TAB per level, and so is its closing brace. The caller provides the indentation of the
   *              first line.<br>
   *
   * @return A textual representation of this Build List, with each nested Build List wrapped in its {@link
   *         NestedBuildListEntry} and indented one more TAB per level.
   */
  private String toString(int level) {
    
    final String baseIndent =    TAB.repeat(level);
    
    final String fieldIndent =   baseIndent + TAB;
    
    final String elementIndent = baseIndent + TAB2;
    
    final StringBuilder sb = new StringBuilder(getClass().getSimpleName()).append(" {").append(NL2).append(fieldIndent);
    
    sb.append("initCommands=").append(removeEndAll(listToString(this.initCommands, null
                                                       , elementIndent, EMPTY
                                                           , NL),               NL)).append(NL2);
                                                           
    sb.append(fieldIndent).append("doPause=").append(this.doPause).append(NL2);
    
    sb.append(fieldIndent).append("entries=").append(entriesToString(this.entries, level + TWO_i)).append(NL2);
    
    sb.append(baseIndent).append('}');
    
    return sb.toString();
  }
  
  
  /**
   * @param entries The entries to represent. Cannot be {@code null}.<br>
   *
   * @param elementLevel The nesting level at which each entry must be indented.<br>
   *
   * @return The textual representation of the given entries, one per line, each indented {@code elementLevel} TABs.
   */
  private static String entriesToString(@NotEmpty List<ModulesEntry> entries, int elementLevel) {
    
    final String elementIndent = TAB.repeat(elementLevel);
    
    final StringBuilder sb = new StringBuilder("ArrayList:");
    
    for (final ModulesEntry entry : entries) {
      
      sb.append(NL2).append(elementIndent).append(entryToString(entry, elementLevel));
    }
    
    return sb.toString();
  }
  
  
  /**
   * @param entry The entry to represent.<br>
   *
   * @param level The nesting level of the given entry, used to indent the nested Build List it may wrap.<br>
   *
   * @return The textual representation of the given entry.
   */
  private static String entryToString(@NotNull ModulesEntry entry, int level) {
    
    final String result;
    
    if (entry instanceof ModuleBlock moduleBlock) {
      
      result = moduleBlock.toString();
    }
    else if (entry instanceof NestedBuildListEntry nestedBuildListEntry) {
      
      result = "NestedBuildListEntry[buildListFile=" + nestedBuildListEntry.buildListFile()
             + ", buildList=" + nestedBuildListEntry.buildList().toString(level) + "]";
    }
    else {
      
      throw new InternalErrorException("Unhandled " + ModulesEntry.class.getSimpleName() + " type: "
                                     + entry.getClass().getName());
    }
    return result;
  }
  
}
