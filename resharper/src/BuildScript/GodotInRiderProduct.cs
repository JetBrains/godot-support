using JetBrains.Application.BuildScript.Compile;
using JetBrains.Application.BuildScript.Solution;
using JetBrains.Build;
using JetBrains.Rider.Backend.BuildScript;
using JetBrains.Util;

namespace JetBrains.ReSharper.Plugins.Godot.BuildScript
{
  /// <summary>
  ///   Defines a bundled plugin which drives adding the referenced packages as a plugin for Rider.
  /// </summary>
  public class GodotInRiderProduct
  {
    public static readonly SubplatformName ThisSubplatformName = new((RelativePath)"Plugins" / "godot-support" / "resharper");

    public static readonly RelativePath PluginFolder = RiderLocations.PluginsFolder / "rider-godot";

    public const string ProductTechnicalName = "Godot";

    public const string PluginId = "com.intellij.rider.godot";

    [BuildStep]
    public static SubplatformComponentForPackagingFast[] ProductMetaDependency(AllAssembliesOnSources allassSrc) =>
      RiderProductComponents.CreateIfOnSources(allassSrc, ThisSubplatformName);
  }
  
  public class GodotDebuggerProduct
  {
      public static readonly SubplatformName SubplatformName = new((RelativePath)"Plugins" / "godot-support" / "debugger" / "debugger-worker");

      public static readonly RelativePath DebuggerFolder = GodotInRiderProduct.PluginFolder / "dotnetDebuggerWorker";

      public const string ProductTechnicalName = "Godot.Debugger";

      [BuildStep]
      public static SubplatformComponentForPackagingFast[] ProductMetaDependency(AllAssembliesOnSources allassSrc) =>
        RiderProductComponents.CreateIfOnSources(allassSrc, SubplatformName);
  }

}