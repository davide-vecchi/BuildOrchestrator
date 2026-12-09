/**
 * Created by Davide on 2026-01-27 .
 */
package build_orchestrator;

import application.AAppContext;
import dfile.file.FileUtilities;
import dlog.log.Log;
import dmaven.MavenArtifactInfo;
import dutil.exception.UserRequestedTermination;
import dutil.exception.exceptions.ExternalProcessException;
import dutil.exception.exceptions.ExternalValueException;
import dutil.exception.exceptions.InternalErrorException;
import dutil.exception.exceptions.InvalidExternalValueException;
import dutil.exception.exceptions.MissingExternalValueException;
import dutil.io.IOUtilities;
import dutil.system.OSUtilities;
import dutil.system.OSUtilities.RunCommandOutcome;
import dutil.value_holder.ObjectAndDescr;
import dutil.value_holder.TwoObjects;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.SystemUtils;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import static build_orchestrator.BuildList.newBuildList;
import static build_orchestrator.BuildOrchestratorMain.CANCEL_CHARS;
import static dfile.file.FileUtilities.assertExistingPath;
import static dfile.file.FileUtilities.assertNonEmpty;
import static dfile.file.FileUtilities.calcPath;
import static dfile.file.FileUtilities.checkIsExistingFile;
import static dfile.file.FileUtilities.getCanonicalPath;
import static dfile.file.FileUtilities.getCanonicalPathAsDescr;
import static dfile.file.FileUtilities.isExistingFolder;
import static dmaven.MavenUtilities.calcMavenArtifactInfo;
import static dmaven.MavenUtilities.calcMvnRepoGroupIdFolder;
import static dmaven.MavenUtilities.calcNonRunnableJarPath;
import static dutil.exception.ExceptionUtilities.calcUnchecked;
import static dutil.exception.ExceptionUtilities.getFullDescriptionWithRootCause;
import static dutil.exception.ExceptionUtilities.getShortDescriptionWithRootCause;
import static dutil.list.text.TextListUtilities.assertNoneBlankNorTrimmable;
import static dutil.list.text.TextListUtilities.listToString;
import static dutil.number.NumberUtilities.L;
import static dutil.number.NumberUtilities.ONE_i;
import static dutil.number.NumberUtilities.ZERO_i;
import static dutil.object.ObjectUtilities.assertDifferentNullness;
import static dutil.object.ObjectUtilities.assertNonNull;
import static dutil.object.ObjectUtilities.assertNull;
import static dutil.object.ObjectUtilities.valueIf;
import static dutil.string.TextUtilities.BACKSLASHChar;
import static dutil.string.TextUtilities.DASH;
import static dutil.string.TextUtilities.DASH80;
import static dutil.string.TextUtilities.DQChar;
import static dutil.string.TextUtilities.NL;
import static dutil.string.TextUtilities.NL2;
import static dutil.string.TextUtilities.NL2T;
import static dutil.string.TextUtilities.NLT;
import static dutil.string.TextUtilities.SLASHChar;
import static dutil.string.TextUtilities.SPACEChar;
import static dutil.string.TextUtilities.SQ;
import static dutil.string.TextUtilities.TAB;
import static dutil.string.TextUtilities.assertNonBlank;
import static dutil.string.TextUtilities.assertNonBlankNorTrimmable;
import static dutil.string.TextUtilities.dq;
import static dutil.string.TextUtilities.dqStr;
import static dutil.string.TextUtilities.parseNotWithinDelimiters;
import static dutil.string.TextUtilities.removeEnd;
import static java.lang.Boolean.FALSE;
import static java.lang.Boolean.TRUE;
import static java.util.Arrays.asList;
import static org.apache.commons.io.FilenameUtils.EXTENSION_SEPARATOR;
import static org.apache.commons.io.FilenameUtils.getExtension;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.apache.commons.lang3.StringUtils.SPACE;
import static org.apache.commons.lang3.StringUtils.isEmpty;


// @formatter:off


/**
 * Build orchestrator for building Java projects with Maven.<br>An instance of this class constitutes the {@link #run()
 * runnable} {@code BuildOrchestrator} app.
 */
@ToString
public final class BuildOrchestrator {
	
	
	/**
	 * The configuration parameters of the {@link BuildOrchestrator} application.
	 */
	@Getter
	private final @NotNull BuildOrchestratorParams params;
	
	/**
	 * The file containing the Build List.
	 */
  @Getter
	private final @NotNull File buildListFile;
	
	/**
	 * The {@link BuildList} resulting from parsing the {@link #buildListFile}. Will be {@code null} before it's
	 * calculated.
	 */
	@Getter
	private BuildList buildList;
	
	/**
	 * Whether to {@link ExternalProcessException terminate} after an {@link #issueInitCommands() Initialization Command}
   * returned an error result.
	 * TODO @@@ MAKE THIS A {@link BuildOrchestratorParams param}.
	 */
	@SuppressWarnings("FieldMayBeStatic")
	private final boolean breakOnInitCommandFailure = true;
	
	/**
	 * Whether the artifact's Maven repo folder must be emptied before writing it. Currently always {@code false}.
	 */
	@SuppressWarnings("FieldMayBeStatic")
	private final boolean emptyArtifactRepoFolder = false;
	
	/**
	 * The outcome of this execution, as far as the process exit code is concerned: {@link
	 * BuildOrchestratorMain.ExitCode#SUCCESS} until a phase fails, in which case it is set to the code of that phase
	 * right before the failure is thrown. {@link BuildOrchestratorMain#runApp(String[])} reads it to choose the code the
	 * process exits with.
	 */
	@Getter
	private BuildOrchestratorMain.ExitCode outcome = BuildOrchestratorMain.ExitCode.SUCCESS;
  
  /**
   * The {@link Journal} for this {@link #run() execution}.
   */
  @Getter
  private Journal journal;
  
	/**
	 * The {@link AAppContext application context}.
	 */
	@Getter
	@EqualsAndHashCode.Exclude
	@ToString.Exclude
	private final @NotNull AAppContext appContext;
	
	/**
	 * The Maven command-line properties that make Maven, and the test JVM it forks, write UTF-8 to their redirected
	 * standard output and error, and that stop Maven from re-encoding what it writes.<br><br>
	 *
	 * A JVM whose standard output is not a console writes it using {@code stdout.encoding}, which defaults to the OS
	 * ANSI code page (e.g. {@code Cp1252} on an Italian Windows) and not to {@code file.encoding}: the latter has been
	 * UTF-8 since Java 18 (JEP 400) and does not govern {@code System.out} when the stream is redirected. With the ANSI
	 * code page, characters it does not contain become {@code ?} and the accented ones become bytes that are invalid
	 * UTF-8, which the parent process turns into U+FFFD when it decodes the captured output. Maven forwards the
	 * command-line properties to the forked test JVM, so the two encoding ones cover the whole chain.<br><br>
	 *
	 * {@code style.color=never} is needed as well, and for a different reason: with colour enabled Maven writes through
	 * its ANSI wrapper, which re-encodes the text - including the test output it captured - to the native code page,
	 * undoing the two properties; with colour disabled the UTF-8 bytes are passed through untouched. Colour has no value
	 * in output that is captured, re-displayed and logged, and the log strips it anyway.
	 */
	static final List<String> MVN_UTF8_OUTPUT_PROPERTIES = List.of("-Dstdout.encoding=UTF-8"
	                                                             , "-Dstderr.encoding=UTF-8"
	                                                             , "-Dstyle.color=never");
	                                                             
	/**
	 * The first letters of the file name of a Maven executable ({@code mvn}, {@code mvn.cmd}, {@code mvn.exe}, ...),
	 * used to recognise the commands that must receive the {@link #MVN_UTF8_OUTPUT_PROPERTIES}.
	 */
	private static final String MVN_COMMAND_PREFIX = "mvn";
	
	
  /**
   * Factory method (see {@link BuildOrchestrator#BuildOrchestrator} for params).
   */
  public static BuildOrchestrator newInstance(@NotNull BuildOrchestratorParams params
                                            , @NotNull File                    buildListFile) {
                                            
    return new BuildOrchestrator(params, buildListFile);
  }
  
	/**
	 * Constructor.
	 *
	 * @param params     {@link #params}.<br>
	 * @param sourceFile {@link #buildListFile}.
	 */
	private BuildOrchestrator(@NotNull BuildOrchestratorParams params, @NotNull File buildListFile) {
		
		this.appContext =    assertNonNull(params.getAppContext());
		
		this.params =        assertNonNull(params);
		
		this.buildListFile = assertNonEmpty(buildListFile);
	}
	
	
	/**
	 * The method that starts the processing.
	 */
	public void run() throws InterruptedException, UserRequestedTermination {
		
		this.journal = Journal.newInstance();
		
		this.buildList = newBuildList(this.buildListFile, (AAppContext) this.appContext);
		
		this.journal.setBuildListFile(this.buildListFile);
		
		this.journal.setIncludedBuildListFiles(this.buildList.getIncludedBuildListFiles());
		
		// Execute the Build List tree: the plan is already flat, with the Initialization Commands of each nested Build
		// List placed right before its first module :
		
		executePlan();
		
		this.appContext.outUserLog(NL2 + DASH80 + NL2 + "Execution journal:" + NL2 + this.journal + NL2 + DASH80);
	}
	
	
	/**
	 * Executes the {@link BuildList#getExecutionPlan() execution plan} of the {@link #buildList Build List}, one step at
	 * a time: each Initialization Command is issued, and each module is built and possibly deployed.
	 *
	 * @throws UserRequestedTermination If the user aborts while a command is pausing.
	 */
	private void executePlan() throws InterruptedException, UserRequestedTermination {
		
		for (final BuildList.ExecutionStep step : this.buildList.getExecutionPlan()) {
			
			if (step instanceof BuildList.InitCommandStep initCommandStep) {
				
				issueInitCommand(initCommandStep);
			}
			else if (step instanceof BuildList.ModuleStep moduleStep) {
				
				buildAndDeployModule(moduleStep);
			}
		}
	}
	
	
	/**
	 * Loops over the entries in the {@link BuildList#getEntries() Modules section} of the {@link #buildList Build List},
	 * and for each {@link BuildList.ModuleStep module step} of the {@link BuildList#getExecutionPlan() execution plan}
	 * executes its {@link BuildList.ModuleBlock#mvnCommand Maven command}.
	 *
	 * @param step The module step to execute. Its {@link BuildList.ModuleStep#doPause() doPause} is {@code false} when
	 *             any Build List in the module's inclusion chain specifies {@code NoPause}.<br>
	 *
	 * @throws UserRequestedTermination If the user aborts while a command is pausing.
	 */
	private void buildAndDeployModule(@NotNull BuildList.ModuleStep step) throws InterruptedException, UserRequestedTermination {
		
		final BuildList.ModuleBlock moduleBlock = step.moduleBlock();
		
		final File pomFolder = new File(getCanonicalPath(moduleBlock.modulePath()));
		
		this.appContext.outUser(NL + DASH80 + NL2 + "Building module in folder " + dq(pomFolder.getPath())
														+ (step.fromNestedBuildList()
														   ? " from Build List " + getCanonicalPathAsDescr(step.sourceBuildListFile())
														   : EMPTY)
														+ " ...");
														
		final List<String> args = withUtf8OutputProperties(parseNotWithinDelimiters(moduleBlock.mvnCommand()
																																							 , SPACEChar, DQChar));
		final TwoObjects<String, String> mvnCmds = calcMvnCmd(args);
		
		final String mvnExecPath = mvnCmds.o2;
		
		final String mvnCmd =      mvnCmds.o1;
		
		String mvnCmdWithPath = calcPath(assertNonBlank(mvnExecPath), assertNonBlank(mvnCmd));
		
		// Calculate the artifact's Maven info (id, group id etc.) :
		
		final String pomFilepath = assertExistingPath(calcPath(pomFolder.getPath(), "pom.xml")
																												 , FALSE);
																												 
		final MavenArtifactInfo mvnArtifactInfo = calcMavenArtifactInfo(pomFilepath, this.appContext.devLog);
		
		// TODO If the Build List specifies a deployment path, validate that the Maven artifact info contain the executable artifact name.
		
		// Empty the folder in the local Maven repo where the build will create the jar (e.g.
		// ".m2\repository\DJavaLibraries\DLog\") :
		
		final ObjectAndDescr<File> mvnRepoArtifactFolder = calcMvnRepoArtifactFolder(mvnArtifactInfo.mvnGroupId()
																																														 , mvnArtifactInfo.mvnArtifactId()
																								 , true);
		if (mvnRepoArtifactFolder.description != null) {
			
			this.appContext.warnUser(NL + mvnRepoArtifactFolder.description);
		}
		if (this.emptyArtifactRepoFolder) {
			
			emptyFolder(getCanonicalPath(mvnRepoArtifactFolder.object), NL + "Emptying artifact's Maven repo folder ");
		}
		// Run the command to build :
		
		final OrchestratorCommandOutcome cmdResult = runOrchestratorCommand(pomFolder, mvnCmdWithPath, true
																			, step.doPause()
																			, step.sourceBuildListFile()
																			, args.subList(ONE_i, args.size()).toArray(new String[ZERO_i]));
		if (cmdResult.exitValue == ZERO_i) {
			
			// : The build command succeeded.
			
			assertNull(cmdResult.exception);
			
			this.appContext.outUser(  NL + "Build successful.");
			
			this.appContext.outDevLog(NL + "The exit code of command :" + NL2T + cmdResult.commandLine + NL + "was " + cmdResult.exitValue + " .");
			
			if (moduleBlock.executableDestPath() != null) {
				
				// : The module has an executable artifact destination path specified, so move the artifact there) :
				
				final String msg = NL + "Deployment from " + dq(pomFolder.getPath()) + " : ";
				
				// Perform the deployment :
				
				this.outcome = BuildOrchestratorMain.ExitCode.DEPLOYMENT;
				
				final BuiltArtifactDeploymentResult deploymentResult = deployBuiltModule(step, mvnArtifactInfo);
				
				if (deploymentResult.failure() == null) {
					
					// : The deployment succeeded.
					
					this.outcome = BuildOrchestratorMain.ExitCode.SUCCESS;
					
					this.appContext.outUser(msg + "successful." + NL2 + deploymentResult.journalEntry.operationDescr);
					
					this.appContext.outDevLog("Deployment info :" + NL2T + deploymentResult);
				}
				else {
					
					// : The deployment failed.
					
					if (deploymentResult.failure().o2 != null) {
						
						throw calcUnchecked(deploymentResult.failure().o2);
					}
					throw new UncheckedIOException(new IOException(msg + "failed :" + NL2T + deploymentResult.failure()));
				}
			}
			else {
				
				// : The module does not have an executable artifact destination path specified.
				
				this.appContext.outUser("No deployment attempted for the module because it does not have an executable artifact destination path specified in the Build List.");
			}
		}
		else {
			
			// : The build command failed.
			
			this.outcome = BuildOrchestratorMain.ExitCode.MODULE_BUILD;
			
			final String errMsg = "Build command " + dq(mvnCmdWithPath) + " failed: " + cmdResult.exception + " (exit code " + cmdResult.exitValue + ").";
			
			this.appContext.errUser(errMsg);
			
			if (cmdResult.exception != null) {
				
				throw calcUnchecked(cmdResult.exception);
			}
			throw new ExternalValueException("Error " + cmdResult.exitValue + " returned from command :" + NL2T + cmdResult.commandLine + NL2 + "executed from folder " + dq(moduleBlock.modulePath()) + ". Error code " + cmdResult.exitValue + " instead of " + ZERO_i + " .");
		}
	}
  
  /**
   * Moves the artifact that was built for the given {@code step} to the artifact destination folder specified in the
   * {@link #buildList} for that module.
   *
   * @param step The {@link BuildList.ModuleStep} containing the {@link BuildList.ModuleBlock} with the build and
   *             deployment info, and the Build List file it comes from.<br>
   *
   * @param mvnArtifactInfo {@link MavenArtifactInfo Info} on the artifact to deploy (artifact id, group id etc.).
   *
   * @return A {@link BuiltArtifactDeploymentResult} describing whether and how the deployment succeeded or failed.
   */
  @NotNull BuiltArtifactDeploymentResult deployBuiltModule(@NotNull BuildList.ModuleStep step
                                                         , @NotNull MavenArtifactInfo     mvnArtifactInfo) {
                                                         
    this.appContext.warnUser(  NL + "Starting deployment to folder " + dq(getCanonicalPath(step.moduleBlock().executableDestPath())) + " ...");
    
    final BuiltArtifactDeploymentResult deploymentResult = moveBuiltArtifact(mvnArtifactInfo, step);
    
    this.journal.addEntry(deploymentResult.journalEntry);
    
    if (deploymentResult.failure() == null) {
      
      // : The deployment succeeded.
      
      this.appContext.warnUser(NL + "Deployment successful.");
    }
    else {
      
      // : The deployment failed.
      
      this.outcome = BuildOrchestratorMain.ExitCode.DEPLOYMENT;
      
      final String errDescr = deploymentResult.failure().o1;
      
      final Exception exception = deploymentResult.failure().o2;
      
      this.appContext.errUser(NL + "Deployment FAILED. Reason :" + NLT + errDescr);
      
      if (exception != null) {
        
        throw calcUnchecked(exception);
      }
    }
    return deploymentResult;
  }
  
  /**
   * @param mvnGroupId {@code <groupId>} of the artifact in the POM file.<br>
   *
   * @param mvnArtifactId {@code <artifactId>} of the artifact in the POM file.<br>
   *
   * @param createIfMissing If the path to return doesn't exist under the {@link BuildOrchestratorParams#mavenRepoFolder
   *                        local Maven repo} (which must exist):<ul><li>If this is {@code true}, the path will be created.</li><li>
   *                        If this is {@code false}, an exception will be thrown.</li></ul>
   *
   * @return In {@link ObjectAndDescr#object object} the path where the artifact must be built, under the {@link BuildOrchestratorParams#mavenRepoFolder
   *         local Maven repo}.<br>This returned path is guaranteed to exist and to be a folder.<br><br>
   *         In {@link ObjectAndDescr#description description} {@code null} if the {@link ObjectAndDescr#object path}
   *         already existed, otherwise textual info that the path has been created.
   *
   * @throws MissingExternalValueException <ul><li>If the {@link BuildOrchestratorParams#mavenRepoFolder local Maven
   *                                               repo} does not exist.</li>
   *
   *                                           <li>If the path to return does not exist and {@code createIfMissing} is {@code
   *                                               false}.</li></ul>
   *
   * @throws InvalidExternalValueException <ul><li>If the {@link BuildOrchestratorParams#mavenRepoFolder local Maven
   *                                               repo} path corresponds to a file instead of a folder.</li>
   *
   *                                           <li>If the path to return corresponds to a file instead of a folder.</li></ul>
   */
  private @NotNull ObjectAndDescr<@NotNull File> calcMvnRepoArtifactFolder(@NotBlank String  mvnGroupId
                                                                         , @NotBlank String  mvnArtifactId
                                                                                   , boolean createIfMissing) {
    final ObjectAndDescr<File> result = new ObjectAndDescr<>();
    
    final String mvnRepoFolder = assertExistingPath(this.params.mavenRepoFolder.value, TRUE);
    
    final String mvnRepoArtifactFolder = calcPath(mvnRepoFolder
                                                            , calcMvnRepoGroupIdFolder(mvnGroupId)
                                                            , assertNonBlankNorTrimmable(mvnArtifactId));
                                                            
    result.object = new File(mvnRepoArtifactFolder);
    
    if (result.object.exists()) {
      
      // : The path to return already exists.
      
      FileUtilities.assertExistingPath(result.object, TRUE);
    }
    else {
      
      // : The path to return does not exist. If requested, create it :
      
      if (! createIfMissing) {
      
        throw new MissingExternalValueException("The path" + NL2T +   getCanonicalPath(result.object) + NL2 + " does not exist.");
      }
      try {
        
        FileUtils.forceMkdir(result.object);
        
        result.description = "Created non-existing path " + dq(getCanonicalPath(result.object));
      }
      catch (IOException e) {
        
        throw calcUnchecked(e);
      }
    }
    return result;
  }
  
  /**
   *  TODO @@@@ FIX COMMENT
   * <ul>
   *   <li>
   *     Deletes the non-runnable jar that the build creates (if it exists).<br><br>That corresponds to the following
   *     command from the old BAT build scripts :<br><br>
   *     {@code DEL %MavenRepoFolder%\IPSG\IPSG-Core\1.0-SNAPSHOT\IPSG-Core-1.0-SNAPSHOT.jar}.<br>
   *   </li>
   *   <li>
   *     Move the runnable jar that the build creates (it must exist).<br><br>That corresponds to the following command
   *     from the old BAT build scripts :<br><br>
   *     {@code MOVE %MavenRepoFolder%\IPSG\IPSG-Core\1.0-SNAPSHOT\IPSG-Core-1.0-SNAPSHOT-jar-with-dependencies.jar
   *                 C:\IPSG\IPSG-Core.jar}.
   *   </li>
   * </ul>
   *
   * @return {@code null} if the deployment succeeds, otherwise in {@link TwoObjects#o1 o1} description of what failed
   *         and, if the failure was due to an exception, in {@link TwoObjects#o2 o2} that exception, otherwise {@code
   *         o2} is {@code null}.
   */
  private @NotNull BuiltArtifactDeploymentResult moveBuiltArtifact(@NotNull MavenArtifactInfo     mvnInfo
                                                                 , @NotNull BuildList.ModuleStep step) {
                                                                 
    final BuildList.ModuleBlock moduleBlock = step.moduleBlock();
    
    final String mvnRepoFolder = assertExistingPath( this.params.mavenRepoFolder.value, true);
    
    assertNoneBlankNorTrimmable(mvnInfo.mvnGroupId(), mvnInfo.mvnArtifactId(), mvnInfo.mvnVersion(), mvnInfo.executableArtifactNameElement(), mvnInfo.executableArtifactName(), mvnRepoFolder);
    
    assertNonEmpty(mvnInfo.pomFile());
    
    final String deploymentInfoDescr = "Deployment info:" + NLT + mvnInfo + NLT + "Maven repo folder: " + dq(mvnRepoFolder) + ".";
    
    BuiltArtifactDeploymentResult result;
    
    final File nonRunnableJar = new File(calcNonRunnableJarPath(mvnRepoFolder, mvnInfo));
    
    final String builtArtifactExtension = FileUtilities.getExtension(nonRunnableJar.getName());
    
    final String runnableJarFilepath = removeEnd(getCanonicalPath(nonRunnableJar)
                                             , builtArtifactExtension)  // %MavenRepoFolder%\DBuildTools\BuildOrchestrator\1.0-SNAPSHOT\BuildOrchestrator-1.0-SNAPSHOT
                                       + DASH + mvnInfo.executableArtifactName()  // -jar-with-dependencies
                                       + builtArtifactExtension;                  // .jar
                                       
    final File runnableJar = new File(runnableJarFilepath);
    
    final String jarCreationPath = getCanonicalPath(nonRunnableJar.getParentFile());
    
    try {
      
      // Delete the non-runnable jar that the build creates (if it exists) :
      // Corresponds to the following command from the old BAT build scripts :
      //
      // DEL %MavenRepoFolder%\IPSG\IPSG-Core\1.0-SNAPSHOT\IPSG-Core-1.0-SNAPSHOT.jar
      
      if (isExistingFolder(jarCreationPath)) {
        
        // : The folder where the jar(s) had to be created exists.
        
        if (nonRunnableJar.exists()) {
          
          this.appContext.outUserLog("Deleting existing non-runnable jar " + getCanonicalPathAsDescr(nonRunnableJar) + " ...");
          
          FileUtils.delete(nonRunnableJar);
        }
        else {
          
          this.appContext.outUserLog("Not needed to delete non-existing non-runnable jar " + getCanonicalPathAsDescr(nonRunnableJar) + ".");
        }
        // Move the runnable jar that the build creates (it must exist) :
        // Corresponds to the following command from the old BAT build scripts :
        //
        //       MOVE %MavenRepoFolder%\IPSG\IPSG-Core\1.0-SNAPSHOT\IPSG-Core-1.0-SNAPSHOT-jar-with-dependencies.jar ^
        //            C:\IPSG\IPSG-Core.jar
        
        final String msg = checkIsExistingFile(runnableJar);
        
        if (msg == null) {
          
          // : The runnable jar to move exists. Move it, first creating the destination folder if needed and deleting
          //   the old jar if it's there :
          
          final File destFolder = new File(moduleBlock.executableDestPath());
          
          if (! isExistingFolder(destFolder.getPath())) {
            
            this.appContext.warnUser(NL + "Creating non-existing artifact destination folder " + getCanonicalPathAsDescr(destFolder) + ".");
            
            FileUtils.forceMkdir(destFolder);
          }
          final File oldRunnableJar = new File(calcPath(moduleBlock.executableDestPath(),
                                                                              runnableJar.getName()));
          if (oldRunnableJar.exists()) {
          
            this.appContext.warnUser(NL + "Overwriting old non-renamed runnable jar " + getCanonicalPathAsDescr(oldRunnableJar) + ".");
            
            FileUtils.delete(oldRunnableJar);
          }
          FileUtils.moveFileToDirectory(runnableJar, destFolder, true);
          
          // Rename the moved runnable jar to its final name, first deleting the old one if it's there :
          
          final String destArtifactFileName = mvnInfo.mvnArtifactId() + EXTENSION_SEPARATOR
                                                                      + getExtension(runnableJar.getName());
                                                                      
          final File destArtifactFile = new File(calcPath(moduleBlock.executableDestPath()
                                                                              , destArtifactFileName));
          if (destArtifactFile.exists()) {
            
            this.appContext.warnUser(NL + "Overwriting old runnable jar " + getCanonicalPathAsDescr(destArtifactFile) + ".");
            
            FileUtils.delete(destArtifactFile);
          }
          FileUtils.moveFile(oldRunnableJar, destArtifactFile); // : This is a renaming.
          
          result = new BuiltArtifactDeploymentResult(
                      new TwoObjects<>(getCanonicalPath(runnableJar)
                                                  , moduleBlock.executableDestPath())
                        , null
                    , Journal.Entry.newInstance(
                      "The built executable artifact" + NL2T + dq(runnableJar.getName())
                             + NL2 + "has been moved to folder"      + NL2T + dq(moduleBlock.executableDestPath())
                             + NL2 + "and renamed to "               + NL2T + dq(destArtifactFile.getName())
                             + NL  + "."                             + NL2  +           deploymentInfoDescr
                    , runnableJar.getParentFile(), null, step.sourceBuildListFile()));
                    
          this.appContext.outUserLog(result.journalEntry.operationDescr);
        }
        else {
          
          // : The runnable jar to move doesn't exist.
          
          result = new BuiltArtifactDeploymentResult(null
                                                 , new TwoObjects<>("Cannot find the built executable artifact file :" + NLT + msg
                                                                           , null)
                                             , Journal.Entry.newInstance(
                                                "The artifact " + runnableJar.getName()
                                                               + " that should have been built has not been moved to folder " + dq(jarCreationPath)
                                                               + " because it was not found." + NL2 + deploymentInfoDescr
                                                 , runnableJar.getParentFile(), null, step.sourceBuildListFile()));
        }
      }
      else {
        
        // : The destination path doesn't exist.
        
        result = new BuiltArtifactDeploymentResult(null
                                               , new TwoObjects<>("The folder where the jar(s) had to be created does not exist :" + NLT + dq(jarCreationPath) + "."
                                                                         , null)
                                           , Journal.Entry.newInstance(
                                                            "The destination folder " + dq(jarCreationPath)
                                                                             + " where the built artifact should have been moved does not exist, so no file was moved."
                                                                             + NL2 + deploymentInfoDescr
                                                             , runnableJar.getParentFile(), null, step.sourceBuildListFile()));
      }
    }
    catch (Exception e) {
      
      this.appContext.outUserLog(getFullDescriptionWithRootCause(e));
      
      result = new BuiltArtifactDeploymentResult(
                                           null
                                             , new TwoObjects<>(e.getClass().getSimpleName() + " : " + e.getLocalizedMessage(), e)
                                         , Journal.Entry.newInstance(
                                                          getShortDescriptionWithRootCause(e)
                                                                         + " (see logs for details) occurred during the requested deployment of artifact "
                                                                         + getCanonicalPathAsDescr(runnableJar) + "." + NL2 + deploymentInfoDescr
                                                           , runnableJar.getParentFile(), null, step.sourceBuildListFile()));
    }
    return result;
  }
  
  /**
   * @param args List where the first element is the OS command (e.g. {@code mvn}) and the subsequent elements are the
   *             args to the OS command (e.g. {@code clean} {@code install} {@code -D skipTests}).
   *
   * @return In {@link TwoObjects#o1 o1} the complete Maven command to issue (including all its args), in the form
   *         required by the current OS.<br><br>
   *         In {@link TwoObjects#o2 o2} the path to the folder where the Maven executable is. This path is already
   *         included in {@link TwoObjects#o1 o1}.
   */
  private @NotNull TwoObjects<String, String> calcMvnCmd(@NotEmpty List<String> args) {
    
    String mvnCmd = args.getFirst();
    
    final String mvnExecPath = assertExistingPath(calcPath(this.params.mavenFolder.value, "bin")
                                                            , TRUE);
                                                            
    if (SystemUtils.IS_OS_WINDOWS && isEmpty(getExtension(mvnCmd))) {
      
      // We are on Windows and in the Module declaration 'mvn' appears without extension, so try to add one :
      
      for (final String ext : asList("cmd", "exe")) {
        
        if (checkIsExistingFile(calcPath(mvnExecPath, mvnCmd + EXTENSION_SEPARATOR + ext)) == null) {
          
          // : The Maven executable exists with this extension.
          
          mvnCmd += EXTENSION_SEPARATOR + ext;
          
          break;
        }
      }
    }
    return new TwoObjects<>(mvnCmd, mvnExecPath);
  }
  
  /**
   * Inserts the {@link #MVN_UTF8_OUTPUT_PROPERTIES} into the given OS command, when the command is Maven.<br><br>
   *
   * The properties go right after the command, so the command line reads, for example, {@code mvn
   * -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dstyle.color=never clean install}; a command that is not Maven is
   * left as it is. Maven is recognised by the file name of the command, so an absolute path to its executable is
   * covered too.
   *
   * @param commandWithArgs The OS command and its args, as parsed from a Build List; the first element is the OS
   *                        command.<br>
   *
   * @return A new list: the given {@code commandWithArgs} with the properties inserted after its first element when
   *         the OS command is Maven, a copy of {@code commandWithArgs} otherwise.
   */
  static @NotNull List<String> withUtf8OutputProperties(@NotEmpty List<String> commandWithArgs) {
    
    final String rawCommand = commandWithArgs.getFirst();
    
    final boolean isQuoted = rawCommand.length() >= 2
                             && rawCommand.charAt(ZERO_i) == DQChar
                             && rawCommand.charAt(rawCommand.length() - ONE_i) == DQChar;
                             
    final String commandWithoutQuotes = isQuoted ?
      rawCommand.substring(ONE_i, rawCommand.length() - ONE_i) : rawCommand;
      
    final int lastSeparatorIndex = Math.max(commandWithoutQuotes.lastIndexOf(BACKSLASHChar)
                                          , commandWithoutQuotes.lastIndexOf(SLASHChar));
                                          
    final String commandLeaf = commandWithoutQuotes.substring(lastSeparatorIndex + ONE_i);
    
    final boolean isMvnCommand = commandLeaf.regionMatches(true, ZERO_i, MVN_COMMAND_PREFIX, ZERO_i
                                                         , MVN_COMMAND_PREFIX.length());
                                                         
    final List<String> result;
    
    if (isMvnCommand) {
      
      // : The command is Maven, so insert the properties right after it :
      
      result = new ArrayList<>(commandWithArgs.size() + MVN_UTF8_OUTPUT_PROPERTIES.size());
      result.add(rawCommand);
      result.addAll(MVN_UTF8_OUTPUT_PROPERTIES);
      result.addAll(commandWithArgs.subList(ONE_i, commandWithArgs.size()));
    }
    else {
      
      // : Not Maven, so leave the command as it was given :
      
      result = new ArrayList<>(commandWithArgs);
    }
    return result;
  }
  
	/**
	 * {@link #runOrchestratorCommand Issues} one {@link BuildList.InitCommandStep Initialization Command}.<br><br>
	 *
	 * Commands are issued one by one, so they won't share shell state with each other; this is the meaning of the note,
	 * found around in the code and in text files of this module, warning that issuing initialization commands is not
	 * implemented yet; it actually kind of is, but with this limitation.
	 *
	 * @param step The {@link BuildList.InitCommandStep step} containing the command to issue, the Build List it comes
	 *             from and whether to pause after issuing it.<br>
	 *
	 * @throws UserRequestedTermination If {@code step} requires a pause and the user responds to the pausing question
	 *                                  with {@code A} (for Abort).
	 */
	private void issueInitCommand(@NotNull BuildList.InitCommandStep step) throws InterruptedException, UserRequestedTermination {
		
		this.appContext.outUser();
		
		final String initCommand = step.command();
		
		final List<String> commandWithArgs = withUtf8OutputProperties(
		                                                        parseNotWithinDelimiters(initCommand, SPACEChar, DQChar));
		                                                        
		final OrchestratorCommandOutcome cmdResult = runOrchestratorCommand(
												 null, commandWithArgs.getFirst(), false
											 , step.doPause()
											 , step.sourceBuildListFile()
											 , commandWithArgs.subList(ONE_i, commandWithArgs.size()).toArray(new String[ZERO_i]));
		if (cmdResult.exitValue != ZERO_i) {
			
			final String errMsg = "Initialization command :" + NL2T + TAB + initCommand + NL2 + " failed: " + cmdResult.exception + " (exit code " + cmdResult.exitValue + ").";
			
			this.appContext.errUser(errMsg);
			
			this.outcome = BuildOrchestratorMain.ExitCode.INIT_COMMAND;
			
			if (this.breakOnInitCommandFailure) {
				
				throw new ExternalProcessException(errMsg);
			}
		}
		else {
			
			assertNull(cmdResult.exception);
		}
		this.journal.addIssuedInitCommand(initCommand, cmdResult);
	}
	
	/**
	 * {@link OSUtilities#runCommand(File, String, long, Log, Function, Function, List, String...) Runs} the given shell
   * command as per the given params.<br>
	 * When the command returns, {@link AAppContext#outUser shows} an <i>OK</i> message if the command succeded, otherwise
	 * a <i>KO</i> {@link AAppContext#errUser message} with the command's {@link Process#exitValue() error code}.<br><br>
	 *
	 * The params of this method are the same as the corresponding ones of {@link OSUtilities#runCommand(File, String, long, Log, Function, Function, List, String...)}.<br><br>
   *
   * When this method returns, no matter the command's outcome, a new {@link Journal.Entry} has been {@link Journal#addEntry
   * added} to the {@link #journal}.
   *
   * @param canRunInScript This method can decide to run the {@code command} in a created temporary shell script,
   *                       together with possible {@link BuildOrchestratorParams#runInScriptIfWin preliminary commands},
   *                       but if this param is {@code false} that is not allowed and the {@code command} will be run
   *                       normally (that is not in a script but through {@link ProcessBuilder ProcessBuilder}), no
   *                       matter what.<br>
   *
   * @param doPause If {@code true}, after {@link OSUtilities#runCommand executing} the {@code command}, {@link IOUtilities#askValue
   *                waits} for the Enter key to be pressed.<br>
	 *
	 * @param sourceBuildListFile The Build List file the given {@code command} comes from; it is recorded in the {@link
	 *                            Journal.Entry} created for the command.
	 *
	 * @return An {@link OrchestratorCommandOutcome} describing the outcome of running the {@code command}.
   *
   * @throws UserRequestedTermination If {@code doPause} is {@code true} and the user responds to the pausing question
   *                                  with {@code A} (for Abort).
	 */
	@SuppressWarnings("MagicNumber")
  private @NotNull OrchestratorCommandOutcome runOrchestratorCommand(          File       folder
                                                                   , @NotBlank String     command
                                                                             , boolean    canRunInScript
                                                                             , boolean    doPause
                                                                   , @NotNull  File       sourceBuildListFile
                                                                             , String ... args) throws InterruptedException, UserRequestedTermination {
    final Journal.Entry resultJournalEntry;
    int                 resultExitValue;
    Exception           resultException;
    
		this.appContext.outUser(NL + "Command: " + dq(command) + "; args: " + asList(args) + NL);
    
    // : Run the command :
    
    long timeMs = System.currentTimeMillis();
    
    RunCommandOutcome cmdOutcome = null;
    
    final Function<String, String> adjustForLog = this.params.captureBuildOutput.value.booleanValue() ?
                                           text -> this.appContext.userIO.screenToPlain(text) : null;
                                           
    final Function<String, String> outToUser =    this.params.showCapturedOutput.value.booleanValue() ?
                                           text -> this.appContext.outAsIsChars(ONE_i, text + NL)   : null;
                                           
    final List<String> runInScriptIfWin =  canRunInScript && SystemUtils.IS_OS_WINDOWS
                                                                   && this.params.runInScriptIfWin.values != null ?
      valueIf(this.params.runInScriptIfWin.values.stream()
                                                      .map(e -> e.value)
                                                      .toList(),Collections.emptyList(),  null)
                                                                                                                  : null;
    try {
      
      cmdOutcome = OSUtilities.runCommand(folder,                                          command
                               ,this.params.commandTimeoutMs.value.longValue(), this.appContext.devLog
                    , adjustForLog,              outToUser
                                        , runInScriptIfWin,     StandardCharsets.UTF_8
                               , args);
                               
      resultExitValue = cmdOutcome.exitValue();
      
      resultException = null;
    }
    catch (IOException e) {
      
      resultExitValue = -101;
      
      resultException = e;
    }
    catch (TimeoutException e) {
      
      resultExitValue = -102;
      
      resultException = e;
    }
    finally {
      
      timeMs = System.currentTimeMillis() - timeMs;
    }
    assertDifferentNullness(cmdOutcome, resultException
                             , "Either runCommand(*) returns (in which case cmdOutcome will be not null and resultException null),"
                                             , NL , "or it throws (in which case cmdOutcome will be null and resultException not null).");
                                             
    final String knownCommandLine = assertNonBlank(
cmdOutcome != null ? cmdOutcome.commandLine()
                           : command + SPACE + listToString(asList(args), EMPTY, EMPTY
                                           , EMPTY,       SPACE));
    if (resultExitValue == ZERO_i) {
      
      if (cmdOutcome == null) {
        
        throw new InternalErrorException("This is never reached because if resultExitValue is 0 then cmdOutcome cannot be null."
                                  + NL + "cmdOutcome will be null only if runCommand(*) throws and the exception is caught here,"
                                  + NL + "but in that case resultExitValue will not be 0 so the execution will not be here."
                                  + NL + "This 'throw' statement is here only to avoid the erroneous IntelliJ NPE warning ("
                                  + SQ + "A \"NullPointerException\" could be thrown; \"cmdOutcome\" is nullable here.)" + SQ
                                  + NL + "and the erroneous SonarQube NPE issue detection (rule \"java:S2259\")");
      }
      this.appContext.outUser(NL  + "The command" + NL2T + cmdOutcome.commandLine()
                                    + NL2 + "executed successfully in " + timeMs + " ms"
                                          + (cmdOutcome.processFolder() != null ?
                                             " from folder " + dq(getCanonicalPath(
                                                                             cmdOutcome.processFolder()))
                                                                                : EMPTY) + ".");
    }
    else {
      
      this.appContext.errUser(NL  + "The command" + NL2T + knownCommandLine
                                    + NL2 + (cmdOutcome != null ? "executed from folder " + dqStr(cmdOutcome.processFolder())
                                                                : "which threw the exception" + NL2T + resultException.getLocalizedMessage())
                                    + NL2 + "resulted in an error (process exit value " + resultExitValue + ")"
                                    + (resultException != null ? " ("  + getShortDescriptionWithRootCause(resultException) + ")"
                                                               : EMPTY) + " in " + timeMs + " ms.");
    }
    // If required, wait for a key to be pressed :
    
    if (doPause) {
      
      this.appContext.doPause(CANCEL_CHARS);
    }
    resultJournalEntry = this.journal.addEntry(Journal.Entry.newInstance(knownCommandLine, folder
                                                                                  , L(timeMs), sourceBuildListFile));
                                                                                  
		return new OrchestratorCommandOutcome(knownCommandLine,assertNonNull(resultJournalEntry)
                                        , resultExitValue,              resultException);
	}
  
  /**
   * @param path The path of the folder to empty.<br>
   *
   * @param msg  Text to {@link AAppContext#outUser show} to the user before the path. May be {@link StringUtils#isEmpty
   *             empty}.
   */
  private void emptyFolder(@NotBlank String path, @NotNull String msg) {
    
    this.appContext.outUser(assertNonNull(msg) + dq(assertNonBlankNorTrimmable(path)) + " .");
    
    try {
      
      final File folder = new File(assertExistingPath(path, TRUE));
      
      FileUtils.cleanDirectory(folder);
      
      if (! FileUtils.isEmptyDirectory(folder)) {
        
        throw new UncheckedIOException(new IOException("Could not empty folder: " + dq(path)));
      }
    }
    catch (IOException e) {
      
      throw calcUnchecked(e);
    }
  }
  
  /**
   * Represents the outcome of {@link #runOrchestratorCommand running an Orchestrator command}.
   *
   * @param commandLine The OS command that generated this outcome.<br>
   *
   * @param journalEntry The Journal Entry that has been created to describe the operation of running the {@code command}.
   *
   * @param exitValue Besides its {@link Process#exitValue() normal values}, this field may have the following custom
   *                  values :<ul><li>-101 ({@link IOException})</li>
   *                              <li>-102 ({@link TimeoutException})</li></ul><br>
   *
   * @param exception If the execution of the {@code command} failed, and the failure was caused by an exception, it is
   *                  this one. So if this is not {@code null} then {@code exitValue} cannot be 0 which would indicate
   *                  success and not failure.
   */
  record OrchestratorCommandOutcome(@NotBlank String    commandLine, @NotNull Journal.Entry journalEntry, int exitValue
                                            , Exception exception) {}
                                            
  /**
   * The result of the operation of deploying a module.
   *
   * @param jarFilepaths {@code null} if the deployment failed. Otherwise in {@link TwoObjects#o1 o1} the filepath where
   *                     the built jar was initially created and in {@link TwoObjects#o2 o2} the folder path where the
   *                     deployment operation moved that jar.<br>
   *
   * @param failure      {@code null} if the deployment succeeded. Otherwise in {@link TwoObjects#o1 o1} description of
   *                     what failed and, if the failure was due to an exception, in {@link TwoObjects#o2 o2} that
   *                     exception, otherwise {@code o2} is {@code null}.<br>
   *
   * @param journalEntry A new {@link JournalEntry} describing the result of the operation.
   */
  record BuiltArtifactDeploymentResult(         TwoObjects<String, String>    jarFilepaths
                                              , TwoObjects<String, Exception> failure
                                     , @NotNull Journal.Entry                 journalEntry) {}
                                     
}
