using JetBrains.Application.BuildScript.Application.Zones;

// The namespace is outside JetBrains.ReSharper.Plugins.Godot: a zone definition must not get the requirements of a namespace ZoneMarker
// ReSharper disable once CheckNamespace
namespace JetBrains.ReSharper.Plugins.GodotActivator
{
    [ZoneDefinition]
    public interface IGodotPluginZone : IZone
    {
    }
}
