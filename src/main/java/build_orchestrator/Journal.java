/**
 * Created by Davide on 2026-02-11 .
 */
package build_orchestrator;

import build_orchestrator.BuildOrchestrator.OrchestratorCommandOutcome;
import dutil.value_holder.TwoObjects;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.File;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static dutil.object.ObjectUtilities.assertNonNull;
import static dutil.string.TextUtilities.assertNonBlank;


// @formatter:off


/**
 * Class to record the performed operations (e.g. {@link BuildOrchestrator#execModulesBuild() builds}, {@link BuildOrchestrator#deployBuiltModule
 * deployments}.<br>A new Journal instance is created for each {@link BuildOrchestrator#run() execution}.
 */
@ToString
public class Journal {
  
  
  /**
   * The {@link File} containing the {@link BuildList} containing the info from which the builds and possible
   * deployments represented by all the {@link #entries} of this Journal have been performed.
   */
  @Getter @Setter
  private File buildListFile;
  
  /**
   * The files of all the Build Lists included, directly or transitively, by the {@link #buildListFile root Build
   * List}, in inclusion order. Empty when the root Build List includes none.
   */
  @Getter @Setter
  private List<File> includedBuildListFiles;
  
  /**
   * Each entry represents an {@link BuildOrchestrator#issueInitCommands() issued Initialization Command} and its
   * outcome.
   * <ul><li>{@link TwoObjects#o1 o1} is the full text of the issued command.</li>
   *     <li>{@link TwoObjects#o2 o2} is a {@link TwoObjects} where:
   *        <ul><li>{@link TwoObjects#o1 o1} is the exit code of the OS process executed for the command (0 means success).</li>
   *            <li>{@link TwoObjects#o2 o2} is {@code null} if the command either succeeded or failed but not with an
   *                exception. Otherwise it's that exception.</li></ul></li></ul>
   */
  @Getter
  private final List<@NotNull TwoObjects<@NotBlank String, @NotNull OrchestratorCommandOutcome>> issuedInitCommands;
  
  /**
   * The {@link Entry entries} of this Journal.
   */
  @Getter
  private final @NotNull List<Entry> entries;
  
  
  /**
   * Factory method (see {@link Journal#Journal} for params).
   */
  public static Journal newInstance() {
    
    return new Journal();
  }
  
  /**
   * Constructor.
   *
   * @param buildListFile {@link #buildListFile}.
   */
  protected Journal() {
    
    this.includedBuildListFiles = new ArrayList<>();
    
    this.issuedInitCommands = new ArrayList<>();
    
    this.entries = new ArrayList<>();
  }
  
  
  /**
   * Adds to this Journal's {@link #issuedInitCommands} list one entry representing an issued Initialization Command and
   * its outcome.
   *
   * @param initCommand
   * @param cmdResult
   */
  void addIssuedInitCommand(@NotBlank String initCommand, @NotNull OrchestratorCommandOutcome cmdResult) {
    
    this.issuedInitCommands.add(new TwoObjects<>(assertNonBlank(initCommand), cmdResult));
  }
  
  /**
   * Appends the given {@code entry} to this Journal's {@link #entries}.
   *
   * @param entry
   *
   * @return The given {@code entry}.
   */
  public Entry addEntry(@NotNull Journal.Entry entry) {
    
    this.entries.add(assertNonNull(entry));
    
    return entry;
  }
  
  /**
   * One entry of the {@link Journal}. It represents <i>one</i> {@link BuildOrchestrator#execModulesBuild() build} with
   * its possible {@link BuildOrchestrator#deployBuiltModule deployment}.
   */
  @ToString
  public static class Entry {
    
    
    /**
     * Description of the operation this entry is about. E.g. the OS command that was issued to start a build.
     */
    final @NotBlank String operationDescr;
    
    /**
     * The folder from which the {@link #operationDescr} was executed. May be {@code null}.
     */
    final File sourceFolder;
    
    /**
     * Milliseconds taken by the {@link #operationDescr operation} to either succeed or fail.<br>If {@code null} it
     * means that for any reason the {@link #operationDescr operation} has not been performed.
     */
    final Long durationMs;
    
    /**
     * The Build List file the {@link #operationDescr operation} comes from: the module's Build List, which is a nested
     * one when the module is built through a {@code BuildList:} reference. May be {@code null} when the operation is
     * not about a module of a Build List.
     */
    final File buildListFile;
    
    /**
     * The time at which this {@link Entry} has been created.
     */
    final Date createdAt;
    
    
    /**
     * @param operationDescr {@link #operationDescr}.<br>
     *
     * @param sourceFolder {@link #sourceFolder}.<br>
     *
     * @param durationMs {@link #durationMs}.<br>
     *
     * @param buildListFile {@link #buildListFile}.
     *
     * @return A new {@link Entry} created with the given params.
     */
    public static Entry newInstance(@NotBlank String operationDescr, File sourceFolder, Long durationMs
                                  , File buildListFile) {
                                  
      return new Entry(operationDescr, sourceFolder, durationMs, buildListFile);
    }
    
    /**
     * Constructor.
     *
     * @param operationDescr {@link #operationDescr}.<br>
     *
     * @param sourceFolder {@link #sourceFolder}.<br>
     *
     * @param durationMs {@link #durationMs}.<br>
     *
     * @param buildListFile {@link #buildListFile}.
     */
    protected Entry(@NotBlank String operationDescr, File sourceFolder, Long durationMs, File buildListFile) {
      
      this.operationDescr = assertNonBlank(operationDescr);
      
      this.sourceFolder =                          sourceFolder;
      
      this.durationMs =                            durationMs;
      
      this.buildListFile =                         buildListFile;
      
      this.createdAt =                             new Date();
    }
    
  }
  
}
