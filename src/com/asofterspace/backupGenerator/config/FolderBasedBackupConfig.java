/**
 * Unlicensed code created by A Softer Space, 2026
 * www.asofterspace.com/licenses/unlicense.txt
 */
package com.asofterspace.backupGenerator.config;

import com.asofterspace.toolbox.io.Directory;
import com.asofterspace.toolbox.utils.Record;

import java.util.List;


public class FolderBasedBackupConfig {

	private final static String KEY_ACCEPT_SMALLER_FILES = "acceptSmallerFiles";
	private final static String KEY_ACCEPT_SMALLER_NOT_EMPTY_FILES = "acceptSmallerButNotEmptyFiles";
	private final static String KEY_ACCEPT_SMALLER_FILES_90_PERC_SD = "acceptSmallerFilesWithin90PercentSizeDiff";
	private final static String KEY_ACCEPT_SMALLER_FILES_95_PERC_SD = "acceptSmallerFilesWithin95PercentSizeDiff";
	private final static String KEY_ACCEPT_SMALLER_FILES_START = "acceptSmallerFilesStartingWith";

	// by default, smaller files on current version than on previous backup are not allowed
	private boolean acceptSmallerFiles = false;
	private boolean acceptSmallerButNotEmptyFiles = false;
	private boolean acceptSmallerFilesWithin90PercentSizeDiff = false;
	private boolean acceptSmallerFilesWithin95PercentSizeDiff = false;
	private String acceptSmallerFilesStartingWith = null;


	public FolderBasedBackupConfig(List<Directory> folders) {
		for (Directory folder : folders) {
			if (folder != null) {
				Record rec = FolderBasedBackupConfigCtrl.getConfigForDir(folder);
				// System.out.println("DEBUG: rec is: " + rec);
				if (rec != null) {
					// if KEY_ACCEPT_SMALLER_FILES is set, read it;
					// if not, use preset default value of acceptSmallerFiles as default
					acceptSmallerFiles =
						rec.getBoolean(KEY_ACCEPT_SMALLER_FILES, acceptSmallerFiles);

					// if KEY_ACCEPT_SMALLER_NOT_EMPTY_FILES is set, read it;
					// if not, use preset default value of acceptSmallerButNotEmptyFiles as default
					acceptSmallerButNotEmptyFiles =
						rec.getBoolean(KEY_ACCEPT_SMALLER_NOT_EMPTY_FILES, acceptSmallerButNotEmptyFiles);

					// if KEY_ACCEPT_SMALLER_FILES_90_PERC_SD is set, read it;
					// if not, use preset default value of acceptSmallerFilesWithin90PercentSizeDiff as default
					acceptSmallerFilesWithin90PercentSizeDiff =
						rec.getBoolean(KEY_ACCEPT_SMALLER_FILES_90_PERC_SD, acceptSmallerFilesWithin90PercentSizeDiff);

					// if KEY_ACCEPT_SMALLER_FILES_95_PERC_SD is set, read it;
					// if not, use preset default value of acceptSmallerFilesWithin95PercentSizeDiff as default
					acceptSmallerFilesWithin95PercentSizeDiff =
						rec.getBoolean(KEY_ACCEPT_SMALLER_FILES_95_PERC_SD, acceptSmallerFilesWithin95PercentSizeDiff);

					// if KEY_ACCEPT_SMALLER_FILES_START is set, use it;
					// if not, keep acceptSmallerFilesStartingWith as null
					acceptSmallerFilesStartingWith =
						rec.getString(KEY_ACCEPT_SMALLER_FILES_START);
				}

				/*
				System.out.println("DEBUG: For " + folder.getCanonicalDirname() + " we have:\n" +
					"acceptSmallerFiles: " + acceptSmallerFiles + "\n" +
					"acceptSmallerButNotEmptyFiles: " + acceptSmallerButNotEmptyFiles + "\n" +
					"acceptSmallerFilesWithin95PercentSizeDiff: " + acceptSmallerFilesWithin95PercentSizeDiff + "\n" +
					"acceptSmallerFilesStartingWith: " + acceptSmallerFilesStartingWith
				);
				*/
			}
		}
	}

	public boolean isSmallerFileAllowed(String localFileName, boolean newOneIsEmpty, long oldSize, long newSize) {

		if (localFileName != null) {
			if (acceptSmallerFilesStartingWith != null) {
				if (localFileName.startsWith(acceptSmallerFilesStartingWith)) {
					return true;
				}
			}
		}

		if (acceptSmallerButNotEmptyFiles) {
			if (!newOneIsEmpty) {
				return true;
			}
		}

		if (acceptSmallerFilesWithin95PercentSizeDiff) {
			// prevent div by 0
			if (oldSize < 1) {
				return true;
			}
			if ((newSize * 100) / oldSize >= 95) {
				return true;
			}
		}

		if (acceptSmallerFilesWithin90PercentSizeDiff) {
			// prevent div by 0
			if (oldSize < 1) {
				return true;
			}
			if ((newSize * 100) / oldSize >= 90) {
				return true;
			}
		}

		return acceptSmallerFiles;
	}

}
