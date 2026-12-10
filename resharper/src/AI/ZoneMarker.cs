using JetBrains.Application.BuildScript.Application.Zones;
using JetBrains.Application.UI.Options.OptionPages;
using JetBrains.ProjectModel;
using JetBrains.ReSharper.Feature.Services.AI;
using JetBrains.ReSharper.Resources.Shell;
using JetBrains.TextControl;
using JetBrains.Rider.Backend.Env;
using JetBrains.Rider.Backend.Product;

namespace JetBrains.ReSharper.Plugins.Godot.AI
{
    [ZoneMarker]
    public class ZoneMarker : IRequire<IRiderProductEnvironmentZone>, IRequire<IRiderFeatureZone>, IRequire<IArtificialIntelligenceZone>,
      IRequire<IProjectModelZone>, IRequire<ITextControlsZone>, IRequire<PsiFeaturesImplZone>, IRequire<IToolsOptionsPageImplZone>
    {
    }
}