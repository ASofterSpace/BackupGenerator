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
	private final static String KEY_ACCEPT_SMALLER_FILES_START = "acceptSmallerFilesStartingWith";

	// by default, smaller files on current version than on previous backup are not allowed
	private boolean acceptSmallerFiles = false;
	private boolean acceptSmallerButNotEmptyFiles = false;
	private String acceptSmallerFilesStartingWith = null;


	public FolderBasedBackupConfig(List<Directory> folders) {
		for (Directory folder : folders) {
			if (folder != null) {
				Record rec = FolderBasedBackupConfigCtrl.getConfigForDir(folder);
				if (rec != null) {
					// if KEY_ACCEPT_SMALLER_FILES is set, read it;
					// if not, use preset default value of acceptSmallerFiles as default
					acceptSmallerFiles =
						rec.getBoolean(KEY_ACCEPT_SMALLER_FILES, acceptSmallerFiles);

					// if KEY_ACCEPT_SMALLER_NOT_EMPTY_FILES is set, read it;
					// if not, use preset default value of acceptSmallerButNotEmptyFiles as default
					acceptSmallerButNotEmptyFiles =
						rec.getBoolean(KEY_ACCEPT_SMALLER_NOT_EMPTY_FILES, acceptSmallerButNotEmptyFiles);

					// if KEY_ACCEPT_SMALLER_FILES_START is set, use it;
					// if not, keep acceptSmallerFilesStartingWith as null
					acceptSmallerFilesStartingWith =
						rec.getString(KEY_ACCEPT_SMALLER_FILES_START);
				}
			}
		}
	}

	public boolean isSmallerFileAllowed(String localFileName, boolean newOneIsEmpty) {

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

		return acceptSmallerFiles;
	}

}
