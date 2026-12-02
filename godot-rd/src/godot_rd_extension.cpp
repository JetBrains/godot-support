#include "godot_rd_extension.h"

#include "utils.h"
#include "FrontendGodotModel/FrontendGodotModel.h"
#include "godot_cpp/classes/config_file.hpp"
#include "godot_cpp/classes/editor_interface.hpp"
#include "godot_cpp/classes/editor_settings.hpp"
#include "godot_cpp/classes/file_system_dock.hpp"
#include "godot_cpp/classes/input_event_key.hpp"
#include "godot_cpp/classes/input_event_mouse_button.hpp"
#include "godot_cpp/classes/os.hpp"
#include "godot_cpp/classes/project_settings.hpp"
#include "godot_cpp/classes/resource_loader.hpp"
#include "godot_cpp/classes/scene_tree.hpp"
#include "godot_cpp/classes/script.hpp"
#include "godot_cpp/classes/time.hpp"
#include "godot_cpp/classes/viewport.hpp"
#include "godot_cpp/classes/window.hpp"


GodotRdExtension *GodotRdExtension::singleton = nullptr;

namespace {
// Checks for a press of Ctrl with no other modifier.
bool is_plain_ctrl_press(const Ref<InputEventKey> &p_key) {
	return p_key->get_keycode() == KEY_CTRL && !p_key->is_shift_pressed() && !p_key->is_alt_pressed() &&
			!p_key->is_meta_pressed();
}
} // namespace

void GodotRdExtension::_enter_tree() {
	singleton = this;
	// Saves are also required for tracking the current scene, since if you just create a new node and then save,
	// the happy path is scene_changed(nullptr) -> scene_saved("<path>"). Deferred, so that the editor is done
	// saving by the time the edited scene is looked at.
	connect("scene_saved", callable_mp(this, &GodotRdExtension::_scene_saved), CONNECT_DEFERRED);
	Ref<Shortcut> debug_cs_shortcut;
	debug_cs_shortcut.instantiate();
	debug_cs_shortcut->set_name("Debug current scene with Rider (C#)");
	EditorInterface::get_singleton()->get_editor_settings()->add_shortcut(debug_current_scene_signal_id
			, debug_cs_shortcut);

	// Like Unreal, enable Ctrl+Ctrl only on Windows because the Air prompt overlay is only available there.
#ifdef _WIN32
	// Watch both existing windows and windows that enter the tree later.
	auto *tree = get_tree();
	tree->connect("node_added", callable_mp(this, &GodotRdExtension::watch_window));
	tree->connect("node_removed", callable_mp(this, &GodotRdExtension::unwatch_window));
	watch_existing_windows(tree->get_root());
#endif
}

void GodotRdExtension::_exit_tree() {
#ifdef _WIN32
	auto *tree = get_tree();
	tree->disconnect("node_added", callable_mp(this, &GodotRdExtension::watch_window));
	tree->disconnect("node_removed", callable_mp(this, &GodotRdExtension::unwatch_window));
	while (!watched_windows.empty()) {
		unwatch_window(*watched_windows.begin());
	}
	last_ctrl_press_ms.reset();
	prompt_requested = false;
#endif

	clear_debug_scene_stopped_callback();
	disconnect("scene_saved", callable_mp(this, &GodotRdExtension::_scene_saved));
	if (singleton == this) {
		singleton = nullptr;
	}
}

void GodotRdExtension::watch_existing_windows(Node *p_node) {
	if (!p_node->is_inside_tree()) {
		return;
	}
	watch_window(p_node);
	for (int i = 0; i < p_node->get_child_count(true); ++i) {
		watch_existing_windows(p_node->get_child(i, true));
	}
}

void GodotRdExtension::watch_window(Node *p_node) {
	auto *window = Object::cast_to<Window>(p_node);
	if (window == nullptr || window->is_embedded() || !watched_windows.insert(window).second) {
		return;
	}
	// Observe input before the viewport routes shortcuts. Include clicks in custom decorations.
	const auto callback = callable_mp(this, &GodotRdExtension::on_watched_window_input);
	window->connect("window_input", callback);
	window->connect("nonclient_window_input", callback);
}

void GodotRdExtension::unwatch_window(Node *p_node) {
	auto *window = Object::cast_to<Window>(p_node);
	if (window == nullptr || watched_windows.erase(window) == 0) {
		return;
	}
	const auto callback = callable_mp(this, &GodotRdExtension::on_watched_window_input);
	window->disconnect("window_input", callback);
	window->disconnect("nonclient_window_input", callback);
}

void GodotRdExtension::on_watched_window_input(const Ref<InputEvent> &p_event) {
	// The outer window already reports input that it sends to an embedded window.
	if (p_event.is_null() || !p_event->is_pressed() || p_event->is_echo()) {
		return;
	}

	// Other events, for example a joypad press, do not affect the gesture.
	const Ref<InputEventKey> key = p_event;
	const Ref<InputEventMouseButton> mouse_button = p_event;
	if (key.is_null() && mouse_button.is_null()) {
		return;
	}

	// A click or a press of another key breaks the gesture.
	if (key.is_null() || !is_plain_ctrl_press(key)) {
		last_ctrl_press_ms.reset();
		prompt_requested = false;
		return;
	}

	const auto now = Time::get_singleton()->get_ticks_msec();
	if (!last_ctrl_press_ms || now - *last_ctrl_press_ms > ctrl_ctrl_max_interval_ms) {
		prompt_requested = false;
	} else if (!prompt_requested) {
		prompt_requested = true;
		emit_signal(request_prompt_signal);
	}
	last_ctrl_press_ms = now;
}

void GodotRdExtension::_shortcut_input(const Ref<InputEvent> &p_event) {
	if (p_event.is_null() || !p_event->is_pressed() || p_event->is_echo()) {
		return;
	}
	const Ref<EditorSettings> settings =
			EditorInterface::get_singleton()->get_editor_settings();
	if (!settings->is_shortcut(debug_current_scene_signal_id, p_event)) {
		return;
	}
	get_viewport()->set_input_as_handled();
	emit_signal(debug_current_scene_signal);
}

void GodotRdExtension::_process(double) {
	auto *editor = EditorInterface::get_singleton();
	if (debug_scene_stopped_callback && (editor == nullptr || !editor->is_playing_scene())) {
		report_debug_scene_stopped();
	}
}

bool GodotRdExtension::is_scene(const String &extension) const {
	return extension == "tscn" || extension == "scn";
}

int GodotRdExtension::get_launch_instance_count() const {
	const auto settings = EditorInterface::get_singleton()->get_editor_settings();
	const bool multiple = settings->get_project_metadata(
			"debug_options", "multiple_instances_enabled", false);
	return multiple
			? static_cast<int>(settings->get_project_metadata("debug_options", "run_instance_count", 1))
			: 1;
}


bool GodotRdExtension::can_debug_current_scene() const {
	if (!Utils::is_csharp_project()) {
		return false;
	}
	auto *editor = EditorInterface::get_singleton();
	if (editor->get_edited_scene_root() == nullptr) {
		UtilityFunctions::push_warning("No scene is open. Open a scene and try again.");
		return false;
	}
	// Godot can be set to launch multiple instances at once, this would make it so one gets attached,
	// and the others stay hanging.
	if (get_launch_instance_count() > 1) {
		UtilityFunctions::push_warning("Disable multiple instances to use the Rider C# debugger.");
		return false;
	}
	return true;
}

bool GodotRdExtension::play_current_scene_with_environment(const Dictionary &environment, std::function<void()> on_stopped) {
	auto *editor = EditorInterface::get_singleton();
	if (!can_debug_current_scene()) {
		return false;
	}
	if (editor->is_playing_scene()) {
		editor->stop_playing_scene();
	}
	// The game process inherits the editor's environment. The C# build in play_current_scene() runs
	// 'dotnet build' first, and it must not get the suspended diagnostic port from Rider. So _run_scene()
	// sets the variables after the build, right before the editor starts the game process.
	launch_environment = environment;
	editor->play_current_scene();
	// Restoring right away is safe only because play_current_scene() starts the game process synchronously:
	// the autosave, the C# build, _run_scene() and OS::create_instance() all run inside this call.
	// If Godot ever defers the launch (for example, to the next frame), the game will not get these variables.
	restore_launch_environment();
	launch_environment.clear();
	const bool playing = editor->is_playing_scene();
	debug_scene_launched = playing;
	if (!playing) {
		UtilityFunctions::print_verbose("[RIDER RD] the editor did not play the current scene");
		UtilityFunctions::push_warning("The Godot editor could not start the current scene.");
		return false;
	}
	debug_scene_stopped_callback = std::move(on_stopped);
	set_process(static_cast<bool>(debug_scene_stopped_callback));
	return true;
}

PackedStringArray GodotRdExtension::_run_scene(const String &p_scene, const PackedStringArray &p_args) const {
	// The editor calls this after the build callbacks and right before it starts the game process.
	if (debug_scene_stopped_callback) {
		this->report_debug_scene_stopped();
	}
	if (launch_environment.is_empty()) {
		debug_scene_launched = false;
	}
	_apply_launch_environment();
	return p_args;
}

void GodotRdExtension::_apply_launch_environment() const {
	if (launch_environment_applied || launch_environment.is_empty()) {
		return;
	}
	launch_environment_applied = true;
	auto *os = OS::get_singleton();
	replaced_environment.clear();
	const Array keys = launch_environment.keys();
	for (int i = 0; i < keys.size(); i++) {
		const String key = keys[i];
		if (key.is_empty()) {
			continue;
		}
		String value = launch_environment[key];
		if (os->has_environment(key)) {
			const String previous_value = os->get_environment(key);
			replaced_environment[key] = previous_value;
			// Keep the diagnostic ports that the editor already has, the runtime accepts a ';'-separated list.
			if (key == "DOTNET_DiagnosticPorts" && !previous_value.is_empty()) {
				value = previous_value.trim_suffix(";") + ";" + value;
			}
		}
		os->set_environment(key, value);
	}
}

void GodotRdExtension::restore_launch_environment() const {
	if (!launch_environment_applied) {
		return;
	}
	launch_environment_applied = false;
	auto *os = OS::get_singleton();
	const Array keys = launch_environment.keys();
	for (int i = 0; i < keys.size(); i++) {
		const String key = keys[i];
		if (key.is_empty()) {
			continue;
		}
		if (replaced_environment.has(key)) {
			os->set_environment(key, replaced_environment[key]);
		} else {
			os->unset_environment(key);
		}
	}
	replaced_environment.clear();
}

void GodotRdExtension::stop_playing_scene() {
	auto *editor = EditorInterface::get_singleton();
	if (editor->is_playing_scene()) {
		editor->stop_playing_scene();
	}
}

void GodotRdExtension::report_debug_scene_stopped() const {
	if (!debug_scene_stopped_callback) {
		return;
	}
	const auto callback = std::exchange(debug_scene_stopped_callback, nullptr);
	const_cast<GodotRdExtension *>(this)->set_process(false);
	callback();
}

void GodotRdExtension::clear_debug_scene_stopped_callback() {
	debug_scene_stopped_callback = {};
	set_process(false);
}

bool GodotRdExtension::is_debug_scene_playing() const {
	auto *editor = EditorInterface::get_singleton();
	return debug_scene_launched && editor != nullptr && editor->is_playing_scene();
}

bool GodotRdExtension::_external_editor_turned_on() const {
	auto settings = EditorInterface::get_singleton()->get_editor_settings();
	return settings->get_setting("text_editor/external/use_external_editor");
}

void GodotRdExtension::open_in_godot(const String &path) {
	UtilityFunctions::print_verbose("[RIDER RD] open in godot ran with: " + path);
	const String resource_path = ProjectSettings::get_singleton()->localize_path(path);
	auto extension = path.get_extension();
	auto *editor = EditorInterface::get_singleton();
	auto focus_in_dock = [editor, resource_path] {
		// Note this is safe even when the file system dock is closed.
		auto *dock = editor->get_file_system_dock();
		dock->navigate_to_path(resource_path);
		dock->make_visible();
	};
	// Always reveal the file in the dock, regardless of how it ends up being opened.
	auto focus_guard = Utils::ScopeGuard([&focus_in_dock] {
		focus_in_dock();
		Utils::focus_godot();
	});

	if (is_scene(extension)) {
		editor->open_scene_from_path(resource_path);
		return;
	}

	auto *resource_loader = ResourceLoader::get_singleton();
	if (!resource_loader->exists(resource_path)) {
		return;
	}
	if (extension == "gd") {
		// If the user has set Rider as external editor, then opening the
		// script with edit_script just pings back to rider.
		if (_external_editor_turned_on()) {
			return;
		}
		Ref<Script> script = resource_loader->load(resource_path);
		// edit_script only opens the script in the script editor, it does not switch the main screen to it.
		editor->set_main_screen_editor("Script");
		editor->edit_script(script);
		return;
	}
	// Godot does not have good support for cs files
	// it opens them pretty much as text files.
	if (extension == "cs") {
		return;
	}
	Ref<Resource> resource = resource_loader->load(resource_path);
	for (const auto editable_ext : editable_extensions) {
		if (extension == editable_ext) {
			editor->edit_resource(resource.ptr());
			return;
		}
	}
}

void GodotRdExtension::set_new_node_opened_callback(std::function<void(Node *)> callback) {
	new_node_opened = std::move(callback);
}

void GodotRdExtension::_scene_saved(const String &path) {
	if (auto *root = EditorInterface::get_singleton()->get_edited_scene_root(); root != nullptr) {
		if (String(root->get_scene_file_path()) == path && new_node_opened) {
			new_node_opened(root);
		}
	}
}

void GodotRdExtension::scene_saved(const String &path) {
	callable_mp(this, &GodotRdExtension::_scene_saved).call_deferred(path);
}

void GodotRdExtension::_bind_methods() {
	ADD_SIGNAL(MethodInfo(request_prompt_signal));
	ADD_SIGNAL(MethodInfo(debug_current_scene_signal));
}
