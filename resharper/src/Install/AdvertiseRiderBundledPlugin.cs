using JetBrains.Build;
using JetBrains.ReSharper.Plugins.Godot.BuildScript;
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
        RiderBundledProductArtifact.CreateCompiledIntoBackendHost(
            GodotInRiderProduct.ProductTechnicalName,
            GodotInRiderProduct.ThisSubplatformName),
        new RiderBundledProductArtifact(
            GodotDebuggerProduct.ProductTechnicalName,
            GodotDebuggerProduct.SubplatformName,
            GodotDebuggerProduct.DebuggerFolder),
      };
    }
  }
}