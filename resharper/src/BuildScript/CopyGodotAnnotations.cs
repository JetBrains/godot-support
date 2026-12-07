using System;
using System.Collections.Generic;
using System.Linq;
using JetBrains.Application.BuildScript;
using JetBrains.Application.BuildScript.Compile;
using JetBrains.Application.BuildScript.Solution;
using JetBrains.Build;
using JetBrains.Util;
using JetBrains.Util.Storage;

namespace JetBrains.ReSharper.Plugins.Godot.BuildScript
{
  public class CopyGodotAnnotations
  {
    [BuildStep]
    public static SubplatformFileForPackagingFast[] Run(AllAssembliesOnEverything allass, ProductHomeDirArtifact homedir)
    {
      if (allass.FindSubplatformByClass<CopyGodotAnnotations>() is SubplatformOnSources subplatform)
      {
        // ExtensionsExternalAnnotationsFileProvider reads the folder that has the id of the loaded package
        const string pluginFolderPackageId = GodotInRiderProduct.PluginId;
        string backendDirPackageId = AllAssembliesLocator.GetSubplatformPackageId(subplatform);
        string[] packageIds = { pluginFolderPackageId, backendDirPackageId };

        FileSystemPath dirAnnotations = homedir.ProductHomeDir / subplatform.Name.RelativePath / "src" / "annotations";
        return dirAnnotations.GetChildFiles().SelectMany(CopyFileToOutputRequest).ToArray();

        IEnumerable<SubplatformFileForPackagingFast> CopyFileToOutputRequest(FileSystemPath path)
        {
          ImmutableFileItem file = ImmutableFileItem.CreateFromDisk(path);
          return packageIds.Select(packageId =>
          {
            RelativePath relativePath = (RelativePath)"Extensions" / packageId / "annotations" / path.Name;
            return new SubplatformFileForPackagingFast(subplatform.Name, file.WithRelativePath(relativePath));
          });
        }
      }

      return Array.Empty<SubplatformFileForPackagingFast>();
    }
  }
}