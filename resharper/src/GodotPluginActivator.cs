using JetBrains.Application.BuildScript.Application.Zones;
using JetBrains.Application.Environment;
using JetBrains.ReSharper.Plugins.Godot.BuildScript;
using JetBrains.Rider.Backend.Env;

// ReSharper disable once CheckNamespace
namespace JetBrains.ReSharper.Plugins.GodotActivator
{
    [ZoneActivator]
    [ZoneMarker(typeof(IRiderBackendFeatureEnvironmentZone))]
    public class GodotPluginActivator(RiderPluginManager riderPluginManager)
        : RiderPluginZoneActivator(riderPluginManager, GodotInRiderProduct.PluginId),
            IActivateDynamic<IGodotPluginZone>;
}
