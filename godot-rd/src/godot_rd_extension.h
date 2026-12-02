#pragma once

#include "godot_cpp/classes/button.hpp"
#include "godot_cpp/classes/control.hpp"
#include "godot_cpp/classes/editor_plugin.hpp"
#include "godot_cpp/classes/wrapped.hpp"
#include "godot_cpp/classes/input_event.hpp"

#include <array>
#include <functional>
#include <optional>
#include <unordered_set>

using namespace godot;

class GodotRdExtension : public EditorPlugin {
	GDCLASS(GodotRdExtension, EditorPlugin)
	static constexpr std::array<const char *, 4> editable_extensions{ "tres", "res", "gdshader", "gdshaderinc" };
	static constexpr auto debug_current_scene_signal_id = "rider_addon/debug_current_scene_in_rider_(c#)";
	static constexpr uint64_t ctrl_ctrl_max_interval_ms = 500;
	// The instance of an editor plugin is created and owned by the editor, so it is published here for the
	// classes which are not plugins themselves.
	static GodotRdExtension *singleton;

	std::function<void(Node *)> new_node_opened;
	std::unordered_set<Window *> watched_windows;
	std::optional<uint64_t> last_ctrl_press_ms;
	bool prompt_requested = false;
	mutable std::function<void()> debug_scene_stopped_callback;
	// The variables from Rider for the game process of the current debug launch.
	Dictionary launch_environment;
	// The values that the launch variables replaced. A key without a previous value is not in the dictionary.
	// The members are mutable, because the editor calls the _run_scene() override through a const method.
	mutable Dictionary replaced_environment;
	mutable bool launch_environment_applied = false;
	mutable bool debug_scene_launched = false;

	bool _external_editor_turned_on() const;
	void _apply_launch_environment() const;
	void restore_launch_environment() const;

	void watch_existing_windows(Node *p_node);
	void watch_window(Node *p_node);
	void unwatch_window(Node *p_node);
	void on_watched_window_input(const Ref<InputEvent> &p_event);
	void _scene_saved(const String &);
	void report_debug_scene_stopped() const;

public:
	static constexpr auto request_prompt_signal = "prompt_requested";
	static constexpr auto debug_current_scene_signal = "debug_current_scene_in_rider_requested";

	void set_new_node_opened_callback(std::function<void(Node *)> callback);

	static GodotRdExtension *get_singleton() { return singleton; }

	void _enter_tree() override;
	void _exit_tree() override;
	void _shortcut_input(const Ref<InputEvent> &p_event) override;
	void _process(double) override;
	PackedStringArray _run_scene(const String &p_scene, const PackedStringArray &p_args) const override;

	void open_in_godot(const String &);
	void scene_saved(const String &);
	bool is_scene(const String &extension) const;
	int get_launch_instance_count() const;

	bool can_debug_current_scene() const;
	bool play_current_scene_with_environment(const Dictionary &environment, std::function<void()> on_stopped);
	bool is_debug_scene_playing() const;
	void stop_playing_scene();
	void clear_debug_scene_stopped_callback();

protected:
	static void _bind_methods();
};
