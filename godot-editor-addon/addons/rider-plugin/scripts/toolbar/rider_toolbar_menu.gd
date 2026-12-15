@tool
extends MenuButton
# Older godot-rd builds find the menu by this global name, so keep it until they are no longer supported.
# Newer godot-rd finds the menu by TOOLBAR_MENU_META. Once the oldest supported Rider does, this class_name can be removed.
class_name RiderToolbarMenu # do not rename - it is used from godot-rd

# An exported game loads every global class when the debugger evaluates an expression.
# Keep this script free of editor-only types and dependencies, so it still parses there.
# The menu logic is in rider_toolbar_menu_controller.gd, which is added as a child of this node.

# godot-rd finds the menu by this meta key (see RiderToolbarItem::is_toolbar_menu). Do not rename.
const TOOLBAR_MENU_META := &"rider_toolbar_menu"
# Only a readable label in the scene tree. Godot may rename the node on a name clash, so do not look the menu up by it.
const TOOLBAR_MENU_NODE_NAME := &"RiderToolbarMenu"

func _init() -> void:
	# Set the meta before the menu enters the tree: godot-rd checks nodes when they are added.
	name = TOOLBAR_MENU_NODE_NAME
	set_meta(TOOLBAR_MENU_META, true)
