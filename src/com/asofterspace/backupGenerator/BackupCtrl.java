/**
 * Unlicensed code created by A Softer Space, 2020
 * www.asofterspace.com/licenses/unlicense.txt
 */
package com.asofterspace.backupGenerator;

import com.asofterspace.backupGenerator.actions.Action;
import com.asofterspace.backupGenerator.config.FolderBasedBackupConfig;
import com.asofterspace.backupGenerator.output.OutputUtils;
import com.asofterspace.backupGenerator.target.IdentifiedTarget;
import com.asofterspace.backupGenerator.target.TargetDrive;
import com.asofterspace.toolbox.io.BinaryFile;
import com.asofterspace.toolbox.io.Directory;
import com.asofterspace.toolbox.io.File;
import com.asofterspace.toolbox.io.TextFile;
import com.asofterspace.toolbox.utils.DateUtils;
import com.asofterspace.toolbox.utils.SortUtils;
import com.asofterspace.toolbox.utils.StrUtils;
import com.asofterspace.toolbox.Utils;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;


public class BackupCtrl {

	private Database database;

	private int checkCounter = 0;
	private int copyCounter = 0;
	private long fileCountTracker = 0;
	private long fileSizeTracker = 0;

	private volatile boolean paused = false;
	private volatile boolean cancelled = false;

	private boolean reportAllActions = true;
	private boolean reportChangingActions = true;


	public BackupCtrl(Database database) {
		this.database = database;
	}

	public void start() {

		String finalRunStr = "cancelled";
		cancelled = false;
		paused = false;

		List<IdentifiedTarget> targets = identifyTargets();

		for (IdentifiedTarget target : targets) {

			if (cancelled) {
				finalizeRun(finalRunStr);
				return;
			}

			OutputUtils.setTarget(target.getName() + " (mounted as " + target.getTargetDir().getDirname() + ")");

			OutputUtils.println("Backing up to " + target + "...");
			List<Action> actions = target.getActions();

			Date backupStartTime = DateUtils.now();

			StringBuilder logLines = new StringBuilder();
			TextFile log = target.getLogfile();
			if (log != null) {
				logLines.append(target.getName() + "\n\n");
				logLines.append("Last backup on: " + DateUtils.serializeDateTime(backupStartTime) + " (still ongoing)\n");
				logLines.append("Then mounted on: " + target.getTargetDir().getAbsoluteDirname() + "\n");

				log.saveContent(logLines);

				logLines.append("\nBacked up folders:");
			}

			List<String> actionLogs = new ArrayList<>();

			for (Action action : actions) {
				Directory destinationParent = target.getTargetDir();
				List<String> sourcePaths = action.getSourcePaths();
				int replicationFactor = action.getReplicationFactor();
				String actionLog = "error";
				try {
					actionLog = startAction(action, sourcePaths, destinationParent, replicationFactor, targets);
					// System.out.println("DEBUG after startAction");
				} catch (Throwable t) {
					StringWriter strWr = new StringWriter();
					PrintWriter prWr = new PrintWriter(strWr);
					t.printStackTrace(prWr);
					actionLog = strWr.toString() + "\nCancelling the rest of the backup run...";
					cancelled = true;
					finalRunStr += " due to exception";
				}

				if (log != null) {
					logLines.append("\n");
					logLines.append(actionLog);
					log.saveContent(logLines);
					actionLogs.add(actionLog);
				}

				// System.out.println("DEBUG couldfinalizeRun " + cancelled);

				if (cancelled) {
					finalizeRun(finalRunStr);
					return;
				}
			}

			if (log != null) {
				logLines = new StringBuilder();
				logLines.append(target.getName() + "\n\n");
				logLines.append("Last backup on: " + DateUtils.serializeDateTime(backupStartTime) + " - " +
					DateUtils.serializeDateTime(DateUtils.now()) + "\n");
				logLines.append("Then mounted on: " + target.getTargetDir().getAbsoluteDirname() + "\n");
				logLines.append("\nBacked up folders:");
				for (String actionLogLine : actionLogs) {
					logLines.append("\n");
					logLines.append(actionLogLine);
				}
				log.saveContent(logLines);
			}
		}

		finalizeRun("done successfully");
	}

	private void finalizeRun(String finalRunStr) {

		// System.out.println("DEBUG callingFinalizeRun()");

		String logFileName = DateUtils.serializeDate(DateUtils.now()) + ".log";
		TextFile logFile = new TextFile(logFileName);
		logFile.setContent(OutputUtils.getErrorLogContent());
		logFile.save();

		if (BackupGenerator.BACKUP_RUN_FILE != null) {
			BackupGenerator.BACKUP_RUN_FILE.delete();
		}

		String smiley = "._.";
		if (finalRunStr.startsWith("done")) {
			smiley = ":)";
		}

		OutputUtils.println("Backup run " + finalRunStr + "! " + smiley);
	}

	private List<IdentifiedTarget> identifyTargets() {

		List<TargetDrive> possibleTargets = database.getTemplatedTargets();
		List<Directory> driveMountPoints = database.getDriveMountPoints();

		System.out.println("");
		System.out.println("Looking for all of these targets:");
		List<String> curOutList = new ArrayList<>();
		for (TargetDrive possibleTarget : possibleTargets) {
			curOutList.add(possibleTarget.getName() + ".txt");
		}
		curOutList = SortUtils.sortAlphabetically(curOutList);
		for (String cur : curOutList) {
			System.out.println(cur);
		}
		System.out.println("");
		System.out.println("In all of these drive mount points:");
		curOutList = new ArrayList<>();
		for (Directory driveMountPoint : driveMountPoints) {
			curOutList.add(driveMountPoint.getAbsoluteDirname());
		}
		curOutList = SortUtils.sortAlphabetically(curOutList);
		for (String cur : curOutList) {
			System.out.println(cur);
		}
		System.out.println("");

		System.out.println("Found these targets:");
		List<IdentifiedTarget> result = new ArrayList<>();

		boolean printedSome = false;
		for (TargetDrive possibleTarget : possibleTargets) {
			for (Directory driveMountPoint : driveMountPoints) {
				File targetIdFile = new File(driveMountPoint, possibleTarget.getName() + ".txt");
				if (targetIdFile.exists()) {
					IdentifiedTarget target = new IdentifiedTarget(possibleTarget, driveMountPoint);
					result.add(target);
					System.out.println(target.toString());
					printedSome = true;
				}
			}
		}
		if (!printedSome) {
			System.out.println("(none)");
		}

		return result;
	}

	private String startAction(Action action, List<String> sourcePaths, Directory destinationParent, int replicationFactor,
		List<IdentifiedTarget> targets) {

		if (cancelled) {
			return "cancelled";
		}

		this.fileCountTracker = 0;
		this.fileSizeTracker = 0;

		List<Directory> sources = new ArrayList<>();
		String sourceLogStr = null;
		String fromStr = "";
		String sep = "";
		for (String sourcePath : sourcePaths) {

			if (sourceLogStr == null) {
				sourceLogStr = sourcePath;
			} else {
				sourceLogStr += " and " + sourcePath;
			}

			// we are listing the sources for this sync or write action, and for each source, we check
			// if the name is like [hdd_12_1]\\blubb (...), so starting with [target], in which case
			// we try to resolve that target to a real directory path
			if (sourcePath.startsWith("[")) {
				sourcePath = sourcePath.substring(1);
				if (!sourcePath.contains("]")) {
					OutputUtils.println("  SOURCE '" + sourcePath + "' MISSING THE ']'!");
					return destinationParent.getAbsoluteDirname() + " (source '" + sourcePath + "' missing the ']'!)";
				}
				String sourceName = sourcePath.substring(0, sourcePath.indexOf("]"));
				sourcePath = sourcePath.substring(sourcePath.indexOf("]") + 1);
				boolean foundTargetAsSource = false;
				for (IdentifiedTarget target : targets) {
					if (sourceName.equals(target.getName())) {
						sourcePath = target.getTargetDir().getAbsoluteDirname() + sourcePath;
						foundTargetAsSource = true;
						break;
					}
				}
				if (!foundTargetAsSource) {
					OutputUtils.println("  SOURCE NOT FOUND: [" + sourceName + "]!");
					return destinationParent.getAbsoluteDirname() + " (source [" + sourceName + "] not found!)";
				}

				sourceLogStr += " (resolved to " + sourcePath + ")";
			}

			// add the source to the list of sources that we will use
			sources.add(new Directory(sourcePath));
			fromStr += sep + sourcePath;
			sep = " and ";
		}
		Directory source = sources.get(0);


		switch (action.getKind()) {
			// allowed action kinds
			case "sync":
			case "writeonly":
			case "writeonly-noreport":
				break;
			default:
				OutputUtils.println("  UNKNOWN ACTION KIND " + action.getKind() + "!");
				return destinationParent.getAbsoluteDirname() + "/" + source.getLocalDirname() +
					" (" + action.getKind() + " unknown!)";
		}


		Directory destination = null;
		Directory renameDestination = null;

		String[] qualifiers = {"actual", "some", "external"};

		for (String qualifier : qualifiers) {

			Directory destinationWithQualifier = new Directory(destinationParent, action.getDestinationName() +
				" (" + qualifier + ")");

			if (destinationWithQualifier.exists()) {

				destination = destinationWithQualifier;

				OutputUtils.println("  Starting " + action.getKind() + " from " + fromStr + " to " +
					destination.getAbsoluteDirname() + " (ignoring replication factor for \"(" + qualifier + ")\" destionations)...");
				break;
			}
		}

		if (destination == null) {

			OutputUtils.println("  Starting " + action.getKind() + " from " + fromStr + " to " +
				destinationParent.getCanonicalDirname() + " > " + action.getDestinationName() +
				" with replication factor " + replicationFactor + "...");

			boolean recursively = false;
			boolean followSymLinks = false;
			List<Directory> destDirs = destinationParent.getAllDirectories(recursively, followSymLinks);
			List<Directory> existingDestDirs = new ArrayList<>();
			for (Directory destDir : destDirs) {
				if (destDir.getLocalDirname().startsWith(action.getDestinationName() + " (")) {
					OutputUtils.println("Considering whether " + destDir.getCanonicalDirname() + " is a destination directory...");
					// ignore non-dated directories (e.g. movies (just in) should be ignored)
					if (getDateFromDirectory(destDir) != null) {
						existingDestDirs.add(destDir);
						OutputUtils.println("Yes, because it has a date attached!");
					} else {
						OutputUtils.println("No, because it has no date attached!");
					}
				}
			}

			Collections.sort(existingDestDirs, new Comparator<Directory>() {
				public int compare(Directory a, Directory b) {
					Date dateA = getDateFromDirectory(a);
					Date dateB = getDateFromDirectory(b);

					return dateA.compareTo(dateB);
				}
			});

			OutputUtils.println("  Found " + existingDestDirs.size() + " existing backups, expecting " +
				replicationFactor + "...");

			// removing oldest backups if there are too many
			while (existingDestDirs.size() > replicationFactor) {
				OutputUtils.println("  Removing " + existingDestDirs.get(0).getAbsoluteDirname() + "...");
				existingDestDirs.get(0).delete();
				existingDestDirs.remove(0);
			}

			Directory datedDestinationToday = new Directory(destinationParent, action.getDestinationName() +
				" (" + DateUtils.serializeDate(DateUtils.now()) + ")");

			if (existingDestDirs.size() == replicationFactor) {

				if (!datedDestinationToday.exists()) {

					// using oldest backup if there are exactly as many as wanted
					destination = existingDestDirs.get(0);

					renameDestination = datedDestinationToday;

				} else {

					// however, if today's backup destination dir already exists, then use that one instead,
					// as we don't want to copy the older one into the newer one afterwards
					// (which fully guards against any problems with re-running backupper several times a day!)
					destination = datedDestinationToday;
				}
			} else {
				// creating new backup set to today if there are fewer than wanted
				destination = datedDestinationToday;
			}
		}

		performAction(action.getKind(), sources, destination, "", action.getIndexRemoteFiles(), action.getIgnore());

		if (cancelled) {
			return "cancelled";
		}

		// once all is done, rename the folder we are backuping into to the current date
		if (renameDestination != null) {
			destination.rename(renameDestination.getLocalDirname());
		}


		// return log line for the log file
		return destination.getLocalDirname() + " from " + sourceLogStr + " containing " +
			fileCountTracker + " files, in total " + StrUtils.longToHumanReadableBytes(fileSizeTracker);
	}

	private void performAction(String kind, List<Directory> sources, Directory destination,
		String curRelPath, boolean indexRemoteFiles, List<String> ignore) {

		OutputUtils.printDir(kind + "ing " + curRelPath + "...");

		List<Directory> curSources = new ArrayList<>();
		for (Directory source : sources) {
			curSources.add(new Directory(source, curRelPath));
		}
		Directory curDestination = new Directory(destination, curRelPath);

		if (curDestination.getDirname().endsWith(" ")) {
			OutputUtils.printerrln("Encountered a directory whose name ends with a space: '" +
				curDestination.getAbsoluteDirname() + "' - ignoring this directory completely " +
				"to prevent problems...", true);
			return;
		}

		if (OutputUtils.getPrintDirectories()) {
			OutputUtils.printDir(kind + "ing " + curDestination.getAbsoluteDirname() + "...");
		}

		curDestination.create();

		boolean recursively = false;
		boolean followSymLinks = false;

		List<File> childFiles = new ArrayList<>();
		for (Directory curSource : curSources) {
			if ((ignore == null) || (ignore.size() < 1)) {
				// System.out.println("DEBUGfiles1");
				childFiles.addAll(curSource.getAllFiles(recursively, followSymLinks));
			} else {
				// System.out.println("DEBUGfiles2");
				for (File childFile : curSource.getAllFiles(recursively, followSymLinks)) {
					if (!ignore.contains(childFile.getLocalFilename())) {
						childFiles.add(childFile);
					}
				}
			}
		}
		// System.out.println("DEBUG childFiles: [" + StrUtils.join(",", childFiles) + "]");

		FolderBasedBackupConfig currentFolderBackupConfig = null;

		for (File sourceFile : childFiles) {
			fileCountTracker++;
			Long sourceSize = sourceFile.getSize();
			long sourceSizel = 0;
			if (sourceSize != null) {
				sourceSizel = sourceSize;
				fileSizeTracker += sourceSizel;
			}

			boolean didPause = false;
			while (paused) {
				didPause = true;
				OutputUtils.println("    [paused]");
				Utils.sleep(1000);
			}
			if (didPause) {
				OutputUtils.println("    [resumed]");
			}

			if (cancelled) {
				OutputUtils.println("    [cancelled]");
				return;
			}

			File destFile = new File(curDestination, sourceFile.getLocalFilename());

			/*
			// if we wanted to refuse following symlinks, we could maybe do something like this...
			// but then again, it is not necessary that the parent-local-names must be inconsistent:
			String absoluteSourceFileName = sourceFile.getAbsoluteFilename();
			String absoluteDestFileName = destFile.getAbsoluteFilename();
			String localSourceParentDirName = (new File(absoluteSourceFileName)).getParentDirectory().getLocalDirname();
			String localDestParentDirName = (new File(absoluteDestFileName)).getParentDirectory().getLocalDirname();
			if (!localSourceParentDirName.equals(localDestParentDirName)) {
				OutputUtils.printerrln("Backup file " + destFile.getAbsoluteFilename() +
					" and source file " + sourceFile.getAbsoluteFilename() +
					" have different parent dir local names - refusing to backup, " +
					" as this indicates we are just looking at symlinks!" , true);
				continue;
			}
			*/

			// the backed up file already exists...
			if (destFile.exists()) {
				Long destSize = destFile.getSize();
				long destSizel = 0;
				if (destSize != null) {
					destSizel = destSize;
				}

				// ... and the backend up file's size is BIGGER...
				if (destSizel > sourceSizel) {
					if (currentFolderBackupConfig == null) {
						currentFolderBackupConfig = new FolderBasedBackupConfig(curSources);
					}
					boolean newOneIsEmpty = (sourceSizel < 1l);
					if (!currentFolderBackupConfig.isSmallerFileAllowed(
						sourceFile.getLocalFilename(), newOneIsEmpty, destSizel, sourceSizel)) {
						// ... report an alarm and skip backing up this file!
						checkCounter++;
						OutputUtils.printerrln("Already backed-up old file " + destFile.getAbsoluteFilename() +
							" is bigger than the new " + sourceFile.getAbsoluteFilename() +
							" - refusing to just automatically replace it!" , true);
						continue;
					}
				}

				Date sourceChangeDate = sourceFile.getChangeDate();
				Date destChangeDate = destFile.getChangeDate();
				// ... however, if the last update times are the same...
				if ((sourceChangeDate != null) && (destChangeDate != null) &&
					DateUtils.isSameDay(sourceChangeDate, destChangeDate)) {

					// ... and the reported sizes are the same...
					if (destSizel == sourceSizel) {
						// ... just regularly skip backing up this file, no alarm needed!
						checkCounter++;
						if (reportAllActions || (checkCounter > 2048)) {
							checkCounter = 0;
							OutputUtils.println("    " + getCounterDisplayStr() + "checking " +
								sourceFile.getAbsoluteFilename() + "... identical to " +
								destFile.getAbsoluteFilename());
						}
						continue;
					}
				}
			}

			// really backup this file
			java.io.File destinationFile = destFile.getJavaFile();

			// create parent directories
			if (destinationFile.getParentFile() != null) {
				destinationFile.getParentFile().mkdirs();
			}

			copyCounter++;
			if (reportAllActions || reportChangingActions || (copyCounter > 1024)) {
				copyCounter = 0;

				OutputUtils.println("    " + getCounterDisplayStr() + "copying " +
					sourceFile.getAbsoluteFilename() + " to " + destFile.getAbsoluteFilename());
			}

			try {
				// attempt to copy the file...
				Files.copy(sourceFile.getJavaPath(), destFile.getJavaPath(),
					StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);

			} catch (IOException e1) {

				if (reportAllActions) {
					OutputUtils.println("    COPY EXCEPTION 1 :: " + e1);
				}

				// ... and in case of problems...
				try {
					// ... attempt to delete the destination file...
					Files.delete(destFile.getJavaPath());
				} catch (IOException eIgnore) {
					// ... but for now do nothing if this fails...

					if (reportAllActions) {
						OutputUtils.println("    DELETE EXCEPTION :: " + eIgnore);
					}
				}
				try {
					// ... then re-attempt to copy...
					Files.copy(sourceFile.getJavaPath(), destFile.getJavaPath(),
						StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);

				} catch (IOException e2) {

					if (reportAllActions) {
						OutputUtils.println("    COPY EXCEPTION 2 :: " + e2);
					}

					boolean allFine = false;

					// ... and if we are told we have no access, check if the content of the file
					// is already perfectly dandy - if so, no need to be unhappy about anything!
					if (e2 instanceof AccessDeniedException) {
						if (reportAllActions) {
							OutputUtils.println("    " + getCounterDisplayStr() + "size comparing " +
								sourceFile.getAbsoluteFilename() + " to " + destFile.getAbsoluteFilename());
						}

						Long destSize = destFile.getSize();
						if ((sourceSize != null) && (destSize != null)) {
							if (sourceSize == destSize) {
								allFine = true;

								// for files smaller than 256 kB, try to explicitly check the files themselves...
								if (sourceSize < 256 * 1024) {
									if (reportAllActions) {
										OutputUtils.println("    binary comparing " + sourceFile.getAbsoluteFilename() +
											" to " + destFile.getAbsoluteFilename());
									}

									BinaryFile sourceBinary = new BinaryFile(sourceFile);
									byte[] sourceData = sourceBinary.loadContent();
									BinaryFile destBinary = new BinaryFile(destFile);
									byte[] destData = destBinary.loadContent();
									if (!Arrays.equals(sourceData, destData)) {
										allFine = false;
									}

									if (reportAllActions) {
										OutputUtils.println("    END OF binary comparing " + sourceFile.getAbsoluteFilename() +
											" to " + destFile.getAbsoluteFilename());
									}
								}
							}
						}
					}

					if (!allFine) {
						// ... and in case of another failure, really do complain about it!
						OutputUtils.printerrln("The file " + sourceFile.getAbsoluteFilename() + " could not be copied to " +
							destFile.getAbsoluteFilename() + " due to first " + toOneLine(e1) + " and then " + toOneLine(e2) +
							" in the second attempt!", true);
					}
				}
			}
		}

		// we really sync
		boolean sync = "sync".equals(kind);

		// we don't sync, but we log output to see what would be done if we would sync
		// (and for writeonly-noreport we do not output this at all so the whole block can be skipped)
		boolean outputAsIfSync = "writeonly".equals(kind);

		if (sync || outputAsIfSync) {

			if (reportAllActions) {
				if (sync) {
					OutputUtils.println("    " + getCounterDisplayStr() + "syncing files...");
				} else {
					OutputUtils.println("    " + getCounterDisplayStr() + "output-as-if-syncing files...");
				}
			}

			// in case of sync, delete files in the destination which are not in the source
			List<File> destChildren = curDestination.getAllFiles(recursively, followSymLinks);

			List<String> sourceLocalFilenames = new ArrayList<>();

			for (File sourceFile : childFiles) {
				sourceLocalFilenames.add(sourceFile.getLocalFilename());
			}

			for (File destChild : destChildren) {

				boolean didPause = false;
				while (paused) {
					didPause = true;
					OutputUtils.println("    [paused]");
					Utils.sleep(1000);
				}
				if (didPause) {
					OutputUtils.println("    [resumed]");
				}

				if (cancelled) {
					OutputUtils.println("    [cancelled]");
					return;
				}

				boolean deletedInSource = true;

				String destLocalFilename = destChild.getLocalFilename();

				for (String sourceLocalFilename : sourceLocalFilenames) {
					if (destLocalFilename.equals(sourceLocalFilename)) {
						deletedInSource = false;
						break;
					}
				}
				if (deletedInSource) {
					if (sync) {
						destChild.delete();
					} else {
						OutputUtils.printerrln("Would delete " + destChild.getAbsoluteFilename() + " if we were not in " + kind + " mode!", false);
					}
				}
			}
		}

		List<Directory> childDirs = new ArrayList<>();
		for (Directory curSource : curSources) {
			if ((ignore == null) || (ignore.size() < 1)) {
				// System.out.println("DEBUGdirs1");
				childDirs.addAll(curSource.getAllDirectories(recursively, followSymLinks));
			} else {
				// System.out.println("DEBUGdirs2");
				for (Directory childDir : curSource.getAllDirectories(recursively, followSymLinks)) {
					if (!ignore.contains(childDir.getLocalDirname())) {
						childDirs.add(childDir);
					}
				}
			}
		}
		// System.out.println("DEBUG childDirs: [" + StrUtils.join(",", childDirs) + "]");

		List<String> childDirRelPathsAlreadyEncountered = new ArrayList<>();
		for (Directory childDir : childDirs) {
			// ensure we use every relative path just once
			// (when we have several sources they might contain the same folders but with different
			// or missing contents, in which case we would otherwise go over the same relative paths
			// multiple times, which we want to avoid as it is unnecessary work and confuses the
			// logged stats)
			String childDirRelPath = curRelPath + childDir.getLocalDirname() + "/";
			if (childDirRelPathsAlreadyEncountered.contains(childDirRelPath)) {
				continue;
			}
			childDirRelPathsAlreadyEncountered.add(childDirRelPath);

			// set ignore to null as we only want to ignore top-level directories
			performAction(kind, sources, destination, childDirRelPath, false, null);

			boolean didPause = false;
			while (paused) {
				didPause = true;
				OutputUtils.println("    [paused]");
				Utils.sleep(1000);
			}
			if (didPause) {
				OutputUtils.println("    [resumed]");
			}

			if (cancelled) {
				OutputUtils.println("    [cancelled]");
				return;
			}
		}

		if (sync || outputAsIfSync) {
			// in case of sync, delete child directories in the destination which are not in the source
			List<Directory> destChildren = curDestination.getAllDirectories(recursively, followSymLinks);

			if (reportAllActions) {
				if (sync) {
					OutputUtils.println("    " + getCounterDisplayStr() + "syncing directories...");
				} else {
					OutputUtils.println("    " + getCounterDisplayStr() + "output-as-if-syncing directories...");
				}
			}

			List<String> sourceLocalDirnames = new ArrayList<>();

			for (Directory sourceDir : childDirs) {
				sourceLocalDirnames.add(sourceDir.getLocalDirname());
			}

			for (Directory destChild : destChildren) {

				boolean didPause = false;
				while (paused) {
					didPause = true;
					OutputUtils.println("    [paused]");
					Utils.sleep(1000);
				}
				if (didPause) {
					OutputUtils.println("    [resumed]");
				}

				if (cancelled) {
					OutputUtils.println("    [cancelled]");
					return;
				}

				boolean deletedInSource = true;
				String destLocalDirname = destChild.getLocalDirname();
				for (String sourceLocalDirname : sourceLocalDirnames) {
					if (destLocalDirname.equals(sourceLocalDirname)) {
						deletedInSource = false;
						break;
					}
				}
				if (deletedInSource) {
					if (sync) {
						destChild.delete();
					} else {
						OutputUtils.printerrln("Would delete " + destChild.getAbsoluteDirname() + " if we were not in " + kind + " mode!", false);
					}
				}
			}
		}

		if (indexRemoteFiles) {
			recursively = false;
			followSymLinks = false;
			List<Directory> destDirs = curDestination.getAllDirectories(recursively, followSymLinks);

			recursively = true;
			String INDEX_FILE_NAME = "remote_index.txt";

			for (Directory destDir : destDirs) {
				List<File> destFiles = destDir.getAllFiles(recursively, followSymLinks);
				String dirName = destDir.getCanonicalDirname();
				List<String> indexContentList = new ArrayList<>();
				for (File destFile : destFiles) {
					if (INDEX_FILE_NAME.equals(destFile.getLocalFilename())) {
						continue;
					}
					String fileName = destFile.getCanonicalFilename();
					if (fileName.startsWith(dirName)) {
						fileName = fileName.substring(dirName.length());
					}
					if (fileName.startsWith("\\")) {
						fileName = fileName.substring(1);
					}
					if (fileName.startsWith("/")) {
						fileName = fileName.substring(1);
					}
					fileName = StrUtils.replaceLast(fileName, "\\", " > ");
					fileName = StrUtils.replaceLast(fileName, "/", " > ");
					indexContentList.add(fileName);
				}
				indexContentList = SortUtils.sortAlphabetically(indexContentList);
				StringBuilder indexContent = new StringBuilder();
				for (String indexContentLine : indexContentList) {
					indexContent.append(indexContentLine);
					indexContent.append("\n");
				}
				String indexStr = indexContent.toString();

				for (Directory source : sources) {
					TextFile sourceIndexFile = new TextFile(new Directory(source, destDir.getLocalDirname()), INDEX_FILE_NAME);
					sourceIndexFile.saveContent(indexStr);
				}
				TextFile destIndexFile = new TextFile(destDir, INDEX_FILE_NAME);
				destIndexFile.saveContent(indexStr);
			}
		}
	}

	private String toOneLine(IOException e) {
		String result = e.toString();
		result = StrUtils.replaceAll(result, "\r", "");
		result = StrUtils.replaceAll(result, "\n", "");
		return result;
	}

	public boolean getReportAllActions() {
		return reportAllActions;
	}

	public void setReportAllActions(boolean reportAllActions) {
		this.reportAllActions = reportAllActions;
	}

	public boolean getReportChangingActions() {
		return reportChangingActions;
	}

	public void setReportChangingActions(boolean reportChangingActions) {
		this.reportChangingActions = reportChangingActions;
	}

	public void cancel() {
		cancelled = true;
		paused = false;
	}

	public void pause() {
		paused = true;
	}

	public void resume() {
		paused = false;
	}

	private Date getDateFromDirectory(Directory dir) {

		String dirname = dir.getDirname();

		if (dirname.lastIndexOf(" (") < 0) {
			return null;
		}

		String dateStr = dirname.substring(dirname.lastIndexOf(" (") + 2);

		if (!dirname.endsWith(")")) {
			return null;
		}

		dateStr = dateStr.substring(0, dateStr.length() - 1);

		return DateUtils.parseDate(dateStr);
	}

	private String getCounterDisplayStr() {
		return fileCountTracker + " done ( " + StrUtils.longToHumanReadableBytes(fileSizeTracker) + "), now ";
	}

}
