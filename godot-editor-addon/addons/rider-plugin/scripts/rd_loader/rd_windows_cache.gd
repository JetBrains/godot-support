@tool
extends RefCounted
class_name RdWindowsCache

static func resolve_loadable_gdextension(gdextension_path: String) -> String:
	if OS.get_name() != "Windows":
		return gdextension_path
	var source_dir := gdextension_path.get_base_dir()
	if _is_dir_writable(source_dir):
		print_verbose("[RIDER RD] godot-rd directory is writable; using original extension: " + gdextension_path)
		return gdextension_path
	var cached_dir := _cached_rd_dir(source_dir)
	var sync_error := _sync_dir(source_dir, cached_dir)
	if sync_error != OK:
		push_warning("[RIDER RD] Failed to sync godot-rd to the editor cache (%s): %s. Trying the original path." % [error_string(sync_error), gdextension_path])
		return gdextension_path
	var cached_gdextension_path := cached_dir.path_join(gdextension_path.get_file())
	print_verbose("[RIDER RD] Using cached godot-rd extension: " + cached_gdextension_path)
	return cached_gdextension_path

static func _is_dir_writable(dir: String) -> bool:
	var probe_path := dir.path_join(".rider-godot-write-probe-%d" % OS.get_process_id())
	var probe_file := FileAccess.open(probe_path, FileAccess.WRITE)
	if probe_file == null:
		print_verbose("[RIDER RD] godot-rd directory is not writable: " + dir)
		return false
	probe_file.close()
	var remove_error := DirAccess.remove_absolute(probe_path)
	if remove_error != OK:
		print_verbose("[RIDER RD] Failed to remove writable probe from godot-rd directory: " + error_string(remove_error))
		return false
	return true

static func _cached_rd_dir(source_dir: String) -> String:
	var source_dir_hash := source_dir.simplify_path().md5_text()
	return EditorInterface.get_editor_paths().get_cache_dir().path_join("rider-godot").path_join(source_dir_hash).path_join("godot-rd")

static func _sync_dir(src: String, dst: String) -> Error:
	var make_dir_error := DirAccess.make_dir_recursive_absolute(dst)
	if make_dir_error != OK:
		return make_dir_error
	var source_gdextension := src.path_join("godot-rd.gdextension")
	var copy_error := DirAccess.copy_absolute(source_gdextension, dst.path_join("godot-rd.gdextension"))
	if copy_error != OK:
		return copy_error
	print_verbose("[RIDER RD] Copied godot-rd cache file: " + dst.path_join("godot-rd.gdextension"))
	var source_platform_dir := src.path_join("windows")
	if not DirAccess.dir_exists_absolute(source_platform_dir):
		return ERR_FILE_NOT_FOUND
	var destination_platform_dir := dst.path_join("windows")
	make_dir_error = DirAccess.make_dir_recursive_absolute(destination_platform_dir)
	if make_dir_error != OK:
		return make_dir_error
	for file_name in DirAccess.get_files_at(source_platform_dir):
		var source_path := source_platform_dir.path_join(file_name)
		var destination_path := destination_platform_dir.path_join(file_name)
		copy_error = DirAccess.copy_absolute(source_path, destination_path)
		if copy_error != OK:
			return copy_error
		print_verbose("[RIDER RD] Copied godot-rd cache file: " + destination_path)
	return OK
