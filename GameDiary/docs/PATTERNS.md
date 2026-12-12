# Seven design patterns

| Pattern | Concrete code | Role and reason |
| --- | --- | --- |
| Adapter | [SteamCatalogAdapter](../catalog/src/main/java/edu/cpp/game/catalog/SteamCatalogAdapter.java), [IgdbAdapter](../catalog/src/main/java/edu/cpp/game/catalog/IgdbAdapter.java), [SteamImport conversion](../sync/src/main/java/edu/cpp/game/sync/Importers.java) | Convert provider JSON, IDs and minute fields into Game and Owned records |
| Strategy | [Importers.Strategy and SteamImport](../sync/src/main/java/edu/cpp/game/sync/Importers.java) | Choose the source-specific owned-library algorithm while keeping job handling independent |
| Factory Method | [Creator, SteamCreator and DemoCreator](../sync/src/main/java/edu/cpp/game/sync/Importers.java) | Creator.run() supplies the stable workflow, and overridden create() methods provide the import strategy |
| State | [PlayState](../library/src/main/java/edu/cpp/game/library/PlayState.java) | Each current state controls its allowed successors, including completion and replay |
| Command | [ImportLibraryCommand](../sync/src/main/java/edu/cpp/game/sync/ImportLibraryCommand.java), [ImportWorker](../sync/src/main/java/edu/cpp/game/sync/ImportWorker.java) | A delivered request becomes an executable object with job/profile arguments and an ImportJobs receiver |
| Builder | [RecapBuilder](../analytics/src/main/java/edu/cpp/game/analytics/RecapBuilder.java) | Analytics assembles annual session measures, most-played title and current shelf measures before constructing the final immutable recap |
| Proxy | [CachedCatalogProxy](../catalog/src/main/java/edu/cpp/game/catalog/CachedCatalogProxy.java) | The catalog endpoint delegates search through a persistent cache that controls when a remote provider is called |

GameProvider is also a strategy abstraction for catalog sources. The seven counted patterns are the rows above.

RabbitMQ is the transport for commands and events. The Command implementation is the executable object and receiver interaction in the sync code. The Factory Method implementation is the overridden creator method.

PlayState uses enum constants with distinct implementations of next(). A target transition is validated before a conditional version update. The proxy has a ten-minute cache, and it stores the title metadata used by the library service.

For the video, trace an import from ImportWorker through ImportLibraryCommand to ImportJobs and the selected creator. Then show PlayState, the catalog proxy and RecapBuilder.
