using JetBrains.Application.UI.Options;
using JetBrains.Application.UI.Options.OptionsDialog;
using JetBrains.Lifetimes;
using JetBrains.ReSharper.Feature.Services.LiveTemplates.Scope;
using JetBrains.ReSharper.Feature.Services.LiveTemplates.Settings;
using JetBrains.ReSharper.LiveTemplates.UI;
using JetBrains.ReSharper.Plugins.Godot.CSharp.FileTemplates.Scope;
using JetBrains.UI.ThemedIcons;
using JetBrains.ViewModels.UI;

namespace JetBrains.ReSharper.Plugins.Godot.CSharp.FileTemplates.Settings
{
    [OptionsPage("RiderGodotFileTemplatesSettings", "Godot C#", typeof(GodotLogoIconsThemedIcons.Godot))]
    public class GodotFileTemplatesOptionsPage : RiderFileTemplatesOptionPageBase
    {
        public GodotFileTemplatesOptionsPage(Lifetime lifetime,
                                             GodotProjectScopeCategoryUIProvider uiProvider,
                                             OptionsPageContext optionsPageContext,
                                             OptionsSettingsSmartContext optionsSettingsSmartContext,
                                             StoredTemplatesProvider storedTemplatesProvider,
                                             ScopeCategoryManager scopeCategoryManager,
                                             IDialogHost dialogHost,
                                             TemplatesUIFactory uiFactory, 
                                             IconHostBase iconHostBase)
            : base(lifetime, uiProvider, optionsPageContext, optionsSettingsSmartContext, storedTemplatesProvider, scopeCategoryManager,
                uiFactory, iconHostBase, dialogHost, "CSHARP")
        {
        }
    }
}