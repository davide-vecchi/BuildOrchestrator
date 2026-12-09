/**
 * Created by Davide on 2026-02-01 .
 */
package build_orchestrator;

import application.AAppContext;
import dutil.exception.UserRequestedTermination;
import dutil.exception.exceptions.InternalErrorException;
import dutil.exception.exceptions.InvalidExternalValueException;
import dutil.exception.exceptions.MissingExternalValueException;
import dutil.exception.exceptions.NonUniqueExternalValueException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.util.List;

import static build_orchestrator.BuildOrchestratorMain.newBuildOrchestrator;
import static build_orchestrator.BuildOrchestratorTestUtilities.newAppContextForTests;
import static dfile.file.FileUtilities.calcPath;
import static dfile.file.FileUtilities.newValidatedFile;
import static dfile.file.FileUtilities.write;
import static dmaven.MavenUtilities.MVN_UTF8_OUTPUT_PROPERTIES;
import static dlog.log.Log.writeLogsHeaders;
import static dtest.TestUtilities.assertFilesEqual;
import static dutil.exception.ExceptionUtilities.calcUnchecked;
import static dutil.number.NumberUtilities.L;
import static dutil.number.NumberUtilities.MINUS1_i;
import static dutil.number.NumberUtilities.TEN_i;
import static dutil.object.ObjectUtilities.assertNonNull;
import static dutil.object.ObjectUtilities.assertNull;
import static dutil.string.TextUtilities.DASH80;
import static dutil.string.TextUtilities.FMT_DT2;
import static dutil.string.TextUtilities.NL;
import static dutil.string.TextUtilities.NL2;
import static dutil.string.TextUtilities.assertNonBlankNorTrimmable;
import static dutil.string.TextUtilities.dq;
import static dutil.system.OSUtilities.setSystemEncodingUTF8;


// @formatter:off


public class BuildOrchestratorTest {
  
  
  private static final String APP_NAME =  BuildOrchestratorTest.class.getSimpleName();
  
  private static final String APP_DESCR = BuildOrchestratorTest.class.getName();
  
  private AAppContext appContext;
  
  
  @BeforeClass
  public void beforeClass() {
    
    setSystemEncodingUTF8();
    
    assertNull(this.appContext);
    
    this.appContext = newAppContextForTests(APP_NAME, APP_DESCR);
  }
  
  @AfterClass
  public void afterClass() {
    
    assertNonNull(this.appContext);
    
    try {
      
      this.appContext.close();
    }
    catch (Exception e) {
      
      throw calcUnchecked(e);
    }
    this.appContext = null;
  }
  
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "01".
   */
  @Test
  public void buildListTest01() throws Exception {
    
    testBuildList("01", this.appContext);
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "02".
   */
  @Test
  public void buildListTest02() throws Exception {
    
    testBuildList("02", this.appContext);
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "03".
   */
  @Test
  public void buildListTest03() throws Exception {
    
    testBuildList("03", this.appContext);
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "04".
   */
  @Test
  public void buildListTest04() throws Exception {
    
    testBuildList("04", this.appContext);
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "05a".
   */
  @Test()
  public void buildListTest05a() throws Exception {
    
    try {
    
      testBuildList("05a", this.appContext);
      
      Assert.fail("An " + InvalidExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (InvalidExternalValueException expected) {
      
      final String expectedStart = "Invalid section name 'InvalidSectionName_MustBeDetectedAsSuch'";
      
      Assert.assertTrue(expected.getMessage().startsWith(expectedStart)
                        , "Exception " + expected.getClass().getSimpleName() + " was thrown as expected, but its message is:"
                                 + NL2 + expected.getMessage() + NL2 + "while it was expected to start with:" + NL2 + expectedStart + NL);
    }
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "05b".
   */
  @Test()
  public void buildListTest05b() throws Exception {
    
    try {
      
      testBuildList("05b", this.appContext);
      
      Assert.fail("An " + InvalidExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (InvalidExternalValueException expected) {
      
      final String expectedStart = "Content found outside of sections";
      
      Assert.assertTrue(expected.getMessage().startsWith(expectedStart)
                        , "Exception " + expected.getClass().getSimpleName() + " was thrown as expected, but its message is:"
                                 + NL2 + expected.getMessage() + NL2 + "while it was expected to start with:" + NL2 + expectedStart + NL);
    }
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "06", and expects it to
   * fail because the two module paths it contains resolve to the same folder despite being written differently.
   */
  @Test()
  public void buildListTest06() throws Exception {
    
    try {
      
      testBuildList("06", this.appContext);
      
      Assert.fail("A " + NonUniqueExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (NonUniqueExternalValueException expected) {
      
      final String expectedStart = "Duplicate module path ";
      
      final String expectedDetails = "at line 19 : it resolves to the same folder as the module path at line 16";
      
      final String actualMessage = expected.getMessage();
      
      Assert.assertTrue(actualMessage.startsWith(expectedStart) && actualMessage.contains(expectedDetails)
                        , "Exception " + expected.getClass().getSimpleName() + " was thrown as expected, but its message is:"
                                  + NL2 + actualMessage + NL2 + "while it was expected to start with " + dq(expectedStart)
                                  + " and to contain " + dq(expectedDetails) + ".");
    }
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "07", and expects it to
   * fail because the two module paths it contains are the same folder written with a trailing separator and with mixed
   * separators.
   */
  @Test()
  public void buildListTest07() throws Exception {
    
    try {
      
      testBuildList("07", this.appContext);
      
      Assert.fail("A " + NonUniqueExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (NonUniqueExternalValueException expected) {
      
      final String expectedStart = "Duplicate module path ";
      
      final String expectedDetails = "at line 19 : it resolves to the same folder as the module path at line 16";
      
      final String actualMessage = expected.getMessage();
      
      Assert.assertTrue(actualMessage.startsWith(expectedStart) && actualMessage.contains(expectedDetails)
                        , "Exception " + expected.getClass().getSimpleName() + " was thrown as expected, but its message is:"
                                  + NL2 + actualMessage + NL2 + "while it was expected to start with " + dq(expectedStart)
                                  + " and to contain " + dq(expectedDetails) + ".");
    }
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "08": a module, a
   * reference to a nested Build List and another module, in that order.
   */
  @Test
  public void buildListTest08() throws Exception {
    
    testBuildList("08", this.appContext);
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "09": a root Build
   * List that only includes a nested one, whose own {@code NoPause} is ineffective because the root already sets it,
   * and which in turn includes a third Build List that inherits it.
   */
  @Test
  public void buildListTest09() throws Exception {
    
    testBuildList("09", this.appContext);
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "10", and expects it
   * to fail because the Build List includes itself.
   */
  @Test()
  public void buildListTest10() throws Exception {
    
    try {
      
      testBuildList("10", this.appContext);
      
      Assert.fail("An " + InvalidExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (InvalidExternalValueException expected) {
      
      final String expectedStart = "Cycle detected at ";
      
      assertMessageStartsWith(expected, expectedStart);
    }
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "11", and expects it
   * to fail because its nested Build List includes the root one back, so the error must carry both positions.
   */
  @Test()
  public void buildListTest11() throws Exception {
    
    try {
      
      testBuildList("11", this.appContext);
      
      Assert.fail("An " + InvalidExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (InvalidExternalValueException expected) {
      
      final String expectedDetails = " -> Cycle detected at ";
      
      assertMessageContains(expected, expectedDetails);
    }
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "12", and expects it
   * to fail because it references the same nested Build List twice.
   */
  @Test()
  public void buildListTest12() throws Exception {
    
    try {
      
      testBuildList("12", this.appContext);
      
      Assert.fail("A " + NonUniqueExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (NonUniqueExternalValueException expected) {
      
      final String expectedStart = "Duplicate Build List reference ";
      
      assertMessageStartsWith(expected, expectedStart);
    }
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "13", and expects it to
   * fail because the nested Build List file it references does not exist.
   */
  @Test()
  public void buildListTest13() throws Exception {
    
    try {
      
      testBuildList("13", this.appContext);
      
      Assert.fail("A " + MissingExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (MissingExternalValueException expected) {
      
      final String expectedDetails = "TestBuildList13-Missing.TXT\" does not exist.";
      
      assertMessageContains(expected, expectedDetails);
    }
  }
  
  /**
   * Calls {@link #testBuildList(String, AAppContext) testBuildList(*)} passing to it the test ID "14", and expects it to
   * fail because the nested Build List it references is not a valid Build List, with the error carrying the position of
   * the reference.
   */
  @Test()
  public void buildListTest14() throws Exception {
    
    try {
      
      testBuildList("14", this.appContext);
      
      Assert.fail("An " + InvalidExternalValueException.class.getSimpleName() + " was expected, instead nothing was thrown.");
    }
    catch (InvalidExternalValueException expected) {
      
      final String expectedDetails = " -> Invalid section name 'InvalidSectionName_MustBeDetectedAsSuch'";
      
      assertMessageContains(expected, expectedDetails);
    }
  }
  
  /**
   * Verifies the {@link BuildList#getExecutionPlan() execution plan} of the Build List of test "08": a root module, the
   * nested Build List's Initialization Command and module at the inclusion point, then the root's last module; declares
   * that the nested list's {@code NoPause} applies to its module only, and that the module that appears in both lists is
   * built twice, once for each list.
   */
  @Test
  public void executionPlanTest08() throws UserRequestedTermination, InterruptedException {
    
    final BuildList buildList = newBuildListForTest("08", this.appContext);
    
    final List<BuildList.ExecutionStep> plan = buildList.getExecutionPlan();
    
    Assert.assertEquals(plan.size(), 5, "Unexpected number of execution steps in the plan of test 08.");
    
    final BuildList.InitCommandStep rootInitStep = (BuildList.InitCommandStep) plan.get(0);
    
    Assert.assertEquals(rootInitStep.command(), "cmd.exe /c echo root-initialization");
    
    Assert.assertTrue(rootInitStep.doPause(), "The root Initialization Command must pause: the root list does not specify NoPause.");
    
    final BuildList.ModuleStep rootModuleStep = (BuildList.ModuleStep) plan.get(1);
    
    Assert.assertEquals(rootModuleStep.moduleBlock().modulePath(), ".");
    
    Assert.assertFalse(rootModuleStep.fromNestedBuildList(), "The second step is a module of the root Build List.");
    
    Assert.assertTrue(rootModuleStep.doPause(), "The root module must pause: no list in its inclusion chain specifies NoPause.");
    
    final BuildList.InitCommandStep nestedInitStep = (BuildList.InitCommandStep) plan.get(2);
    
    Assert.assertEquals(nestedInitStep.command(), "cmd.exe /c echo nested-initialization");
    
    Assert.assertFalse(nestedInitStep.doPause(), "The nested Initialization Command must not pause: the nested list specifies NoPause.");
    
    final BuildList.ModuleStep nestedModuleStep = (BuildList.ModuleStep) plan.get(3);
    
    Assert.assertEquals(nestedModuleStep.moduleBlock().modulePath(), ".");
    
    Assert.assertTrue(nestedModuleStep.fromNestedBuildList(), "The fourth step is a module of a nested Build List.");
    
    Assert.assertFalse(nestedModuleStep.doPause(), "The nested module must not pause: the nested list specifies NoPause.");
    
    final BuildList.ModuleStep lastModuleStep = (BuildList.ModuleStep) plan.get(4);
    
    Assert.assertEquals(lastModuleStep.moduleBlock().modulePath(), "src\\test\\resources");
    
    Assert.assertFalse(lastModuleStep.fromNestedBuildList(), "The fifth step is a module of the root Build List.");
    
    Assert.assertTrue(lastModuleStep.doPause(), "The last root module must pause: no list in its inclusion chain specifies NoPause.");
    
    Assert.assertEquals(buildList.getIncludedBuildListFiles().size(), 1, "Exactly one Build List is included by the Build List of test 08.");
  }
  
  /**
   * Verifies the {@link BuildList#getExecutionPlan() execution plan} of the Build List of test "09": the root list
   * includes a nested one, which specifies an ineffective {@code NoPause} and includes a third list; all the modules
   * must not pause, because the root list specifies {@code NoPause}.
   */
  @Test
  public void executionPlanTest09() throws UserRequestedTermination, InterruptedException {
    
    final BuildList buildList = newBuildListForTest("09", this.appContext);
    
    final List<BuildList.ExecutionStep> plan = buildList.getExecutionPlan();
    
    Assert.assertEquals(plan.size(), 2, "Unexpected number of execution steps in the plan of test 09.");
    
    for (final BuildList.ExecutionStep step : plan) {
      
      final BuildList.ModuleStep moduleStep = (BuildList.ModuleStep) step;
      
      Assert.assertTrue(moduleStep.fromNestedBuildList(), "Both modules of test 09 come from nested Build Lists.");
      
      Assert.assertFalse(moduleStep.doPause(), "No module of test 09 must pause: the root list specifies NoPause.");
    }
    Assert.assertEquals(buildList.getIncludedBuildListFiles().size(), 2, "The Build List of test 09 includes two Build Lists.");
  }
  
  /**
   * Verifies the mapping from the exception a run ends with to the process exit code, for the cases where no phase of
   * the run recorded an outcome of its own.
   */
  @Test
  public void exitCodeTest() {
    
    Assert.assertEquals(BuildOrchestratorMain.calcExitCode(null, new IllegalArgumentException("usage"))
                      , BuildOrchestratorMain.ExitCode.USAGE
                      , "An usage error must map to the usage exit code.");
                      
    Assert.assertEquals(BuildOrchestratorMain.calcExitCode(null, new InvalidExternalValueException("build list"))
                      , BuildOrchestratorMain.ExitCode.BUILD_LIST_OR_CONFIGURATION
                      , "A Build List or configuration error must map to its own exit code.");
                      
    Assert.assertEquals(BuildOrchestratorMain.calcExitCode(null, new UncheckedIOException(new IOException("boom")))
                      , BuildOrchestratorMain.ExitCode.UNEXPECTED
                      , "Any other exception must map to the unexpected-error exit code.");
                      
    Assert.assertEquals(BuildOrchestratorMain.calcExitCode(null, new MissingExternalValueException("missing"))
                      , BuildOrchestratorMain.ExitCode.BUILD_LIST_OR_CONFIGURATION
                      , "A missing-value error must map to the Build List or configuration exit code.");
  }
  
  /**
   * Verifies {@link BuildOrchestrator#withUtf8OutputProperties(List)}: a Maven command gets the three UTF-8 output
   * properties right after it, whatever the spelling of its executable, while a command that is not Maven is left
   * untouched.
   */
  @Test
  public void utf8OutputPropertiesTest() {
    
    Assert.assertEquals(MVN_UTF8_OUTPUT_PROPERTIES
                      , List.of("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Dstyle.color=never")
                      , "The properties must be the three documented ones.");
                      
    assertUtf8OutputProperties(List.of("mvn", "clean", "install")
                             , "mvn", "A bare Maven command");
                             
    assertUtf8OutputProperties(List.of("MVN", "clean", "install")
                             , "MVN", "Maven's name is case-insensitive");
                             
    assertUtf8OutputProperties(List.of("mvn.cmd", "clean", "install")
                             , "mvn.cmd", "Maven's Windows launcher");
                             
    assertUtf8OutputProperties(List.of("H:\\Tools\\Maven\\bin\\mvn.cmd", "clean", "install")
                             , "H:\\Tools\\Maven\\bin\\mvn.cmd", "An absolute path to Maven's launcher");
                             
    assertUtf8OutputProperties(List.of("\"H:\\Tools\\Maven\\bin\\mvn.cmd\"", "clean", "install")
                             , "\"H:\\Tools\\Maven\\bin\\mvn.cmd\"", "A quoted absolute path to Maven's launcher");
                             
    Assert.assertEquals(BuildOrchestrator.withUtf8OutputProperties(List.of("chcp", "65001"))
                      , List.of("chcp", "65001")
                      , "A command that is not Maven must be left as it is.");
  }
  
  /**
   * Asserts that a Maven command receives the UTF-8 output properties right after it, with its args left in order.
   *
   * @param commandWithArgs The command to process.<br>
   *
   * @param expectedCommand The first element the result must have.<br>
   *
   * @param description What the case verifies.
   */
  private static void assertUtf8OutputProperties(@NotEmpty List<String> commandWithArgs
                                               , @NotBlank String       expectedCommand
                                               , @NotBlank String       description) {
                                               
    final List<String> result = BuildOrchestrator.withUtf8OutputProperties(commandWithArgs);
    
    Assert.assertEquals(result.size(), commandWithArgs.size() + 3, description + " : the three properties must be added.");
    
    Assert.assertEquals(result.getFirst(), expectedCommand, description + " : the command must be kept as written.");
    
    Assert.assertEquals(result.subList(1, 4), MVN_UTF8_OUTPUT_PROPERTIES
                      , description + " : the properties must go right after the command.");
                      
    Assert.assertEquals(result.subList(4, result.size()), commandWithArgs.subList(1, commandWithArgs.size())
                      , description + " : the args must be kept in order.");
  }
  
  /**
   * Asserts that the given exception's message starts with the given text.
   *
   * @param exception The exception whose message must be verified.<br>
   *
   * @param expectedStart The text the message must start with.<br>
   */
  private static void assertMessageStartsWith(@NotNull RuntimeException exception, @NotBlank String expectedStart) {
    
    Assert.assertTrue(exception.getMessage().startsWith(expectedStart)
                      , "Exception " + exception.getClass().getSimpleName() + " was thrown as expected, but its message is:"
                                + NL2 + exception.getMessage() + NL2 + "while it was expected to start with:" + NL2 + expectedStart + NL);
  }
  
  /**
   * Asserts that the given exception's message contains the given text.
   *
   * @param exception The exception whose message must be verified.<br>
   *
   * @param expectedDetails The text the message must contain.<br>
   */
  private static void assertMessageContains(@NotNull RuntimeException exception, @NotBlank String expectedDetails) {
    
    Assert.assertTrue(exception.getMessage().contains(expectedDetails)
                      , "Exception " + exception.getClass().getSimpleName() + " was thrown as expected, but its message is:"
                                + NL2 + exception.getMessage() + NL2 + "while it was expected to contain:" + NL2 + expectedDetails + NL);
  }
  
  /**
   * {@link BuildOrchestratorMain#newBuildOrchestrator Creates} a {@link BuildOrchestrator} configured for the given
   * test ID, and loads its Build List.
   *
   * @param testID Identifies the set of data used by a specific test ran by this method, and therefore the configuration
   *               file to use.<br>
   *
   * @param ac The {@link AAppContext application context}.<br>
   *
   * @return The {@link BuildList} loaded from the Build List file the configuration of the given {@code testID}
   *         specifies.
   */
  private static BuildList newBuildListForTest(@NotBlank String testID, @NotNull AAppContext ac)
                                                              throws UserRequestedTermination, InterruptedException {
                                                              
    final BuildOrchestrator orchestrator = newBuildOrchestrator(null, "_TestBuildList" + testID, ac);
    
    return BuildList.newBuildList(orchestrator.getBuildListFile(), ac);
  }
  
  /**
   * {@link BuildOrchestratorMain#newBuildOrchestrator Creates} and {@link BuildOrchestrator#run() run}s a {@link
   *        BuildOrchestrator} instance loading a Build List identified through the given {@code testID}, saves it to
   *        file, and if that file is different from the corresponding "OK" file fails the test.
   *
   * @param testID Identifies the set of data used by a specific test ran by this method. E.g. "{@code 01}".<br>Used to:<ul>
   *               <li>{@link AAppContext#outUser show} it in the console to indicate which test method is running.</li>
   *               <li>Choose the BuildOrchestrator config file to use to run the test.</li></ul>
   */
  private static void testBuildList(@NotBlank String testID, @NotNull AAppContext ac) throws Exception {
    
    ac.outUser(NL2 + DASH80 + NL + "Method testBuildList with ID " + dq(assertNonBlankNorTrimmable(testID)) + " :" + NL);
    
    ac.showLogInfo();
    
    try {
      
      writeLogsHeaders(ac.screenLog, ac.userLog, ac.devLog, APP_NAME, APP_DESCR);
      
      final String testDataPath = calcPath("src", "test", "resources");
      
      ac.outUser(NL + "testDataPath calculated as " + dq(testDataPath) + "." + NL);
      
      // 'orchestrator.run()' not called, because this test doesn't test the whole build process but just the loading of
      // the Build List.
      
      // Create a Build List, save it to file and compare the file with the expected one :
      
      final BuildList buildList = newBuildListForTest(testID, ac);
      
      final File fileTest = newValidatedFile(calcPath(testDataPath, "TEST-BuildList-" + testID + ".DUMP")
                                       , false, MINUS1_i);
                                       
      write(fileTest, buildList.toString(), null);
      
      final File fileOK = newValidatedFile(calcPath(testDataPath, fileTest.getName() + "-{OK}")
                                     , true, TEN_i);
                                     
      assertFilesEqual(fileTest, fileOK, L(10));
      
      ac.outUser("Build List successfully compared with expected (" + fileOK.length() + " bytes).");
      
      ac.outUser(NL + LocalDateTime.now().format(FMT_DT2));
    }
    catch (UserRequestedTermination e) {
      
      throw new InternalErrorException(e);
    }
    finally {
      
      ac.showLogInfo();
    }
  }
  
}
