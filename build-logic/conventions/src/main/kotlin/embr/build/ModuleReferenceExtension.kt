package embr.build

import org.gradle.api.file.ConfigurableFileCollection

abstract class ModuleReferenceExtension {
    abstract val javascript: ConfigurableFileCollection
}
