/**
 * Unlicensed code created by A Softer Space, 2026
 * www.asofterspace.com/licenses/unlicense.txt
 */
package com.asofterspace.backupGenerator.config;

import com.asofterspace.toolbox.io.Directory;
import com.asofterspace.toolbox.io.JsonFile;
import com.asofterspace.toolbox.io.JsonParseException;
import com.asofterspace.toolbox.utils.Record;

import java.util.HashMap;
import java.util.Map;


public class FolderBasedBackupConfigCtrl {

	private static Map<String, Record> pathToConfigMap = null;


	public static void init() {

		pathToConfigMap = new HashMap<>();

		JsonFile folderBasedConfig = new JsonFile("config/folderBasedConfig.json");
		folderBasedConfig.createParentDirectory();
		try {
			Record root = folderBasedConfig.getAllContents();
			for (String key : root.getKeys()) {
				if (key != null) {
					// we ensure keys always have trailing slashes
					if (!key.endsWith("/")) {
						key += "/";
					}
					pathToConfigMap.put(key, root.get(key));
				}
			}
		} catch (JsonParseException e) {
			System.err.println("FolderBasedBackupConfigCtrl: Oh no!");
			e.printStackTrace(System.err);
			System.exit(1);
		}

		folderBasedConfig.save();
	}

	public static Record getConfigForDir(Directory directory) {
		String dirPath = directory.getCanonicalDirname();
		if (!dirPath.endsWith("/")) {
			dirPath += "/";
		}

		Record result = pathToConfigMap.get(dirPath);
		if (result != null) {
			return result;
		}

		// while not found, look further up (so if /foo/bar/ has config, and we are now touching
		// /foo/bar/blubb/blobb/, then we search for /foo/bar/blubb/ and /foo/bar/ up until we
		// find the local-est one applicable - or ends at filesystem boundary)
		while (dirPath.length() > 1) {
			dirPath = dirPath.substring(0, dirPath.length() - 1);
			int pos = dirPath.lastIndexOf("/");
			if (pos < 0) {
				break;
			}
			dirPath = dirPath.substring(0, pos+1);
			result = pathToConfigMap.get(dirPath);
			if (result != null) {
				return result;
			}
		}

		return null;
	}

}
