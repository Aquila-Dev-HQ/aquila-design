package dev.aquilacms.design.editor;

import java.util.List;

/**
 * What one folder in the fonts folder holds.
 *
 * @param name     the folder's name, which is the family's
 * @param faces    the files that have a weight and a style
 * @param unplaced the files, relative to the fonts folder, that have none yet
 * @param problems what is wrong in the folder
 */
public record FontFamily(String name, List<FontFace> faces, List<String> unplaced, List<String> problems) {
}
