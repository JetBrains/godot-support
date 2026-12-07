using JetBrains.Build;
using JetBrains.ReSharper.Plugins.Godot.BuildScript;
using JetBrains.Rider.Backend.BuildScript;
using JetBrains.Rider.Backend.Install;

namespace JetBrains.ReSharper.Plugins.Godot.Install
{
  public static class AdvertiseRiderBundledPlugin
  {
    [BuildStep]
    public static RiderBundledProductArtifact[] ShipGodotWithRider()
    {
      return new[]
      {
        new RiderBundledProductArtifact(
            GodotInRiderProduct.ProductTechnicalName,
            GodotInRiderProduct.ThisSubplatformName,
            RiderLocations.DotFilesFolder,
          allowCommonPluginFiles: false),
        new RiderBundledProductArtifact(
            GodotDebuggerProduct.ProductTechnicalName,
            GodotDebuggerProduct.SubplatformName,
            GodotDebuggerProduct.DebuggerFolder,
            allowCommonPluginFiles: false),
      };
    }
  }
}