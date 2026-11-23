using JetBrains.NUnitExtensions;

namespace JetBrains.ReSharper.Plugins.Godot.Rider.Debugger.Tests
{
    public class GodotBackendChecklistAttribute(params string[] checklistItems) :
        ChecklistAttribute(ChecklistPath, checklistItems)
    {
        public const string ChecklistPath = "rider/test/cases/testData/checklists/Godot(backend).md";
    }
}
