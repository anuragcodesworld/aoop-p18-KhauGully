# Part 3 - Anup: persistence, the service facade and the console

## Your major piece
You own **the application**: the file format, the `OrderService` facade that the UI talks to, and the menu-driven console.
You depend only on interfaces from Anurag's base, so you never wait for Jaivardhan: your tests use a fake dispatcher.

## Files you own (copy this folder's contents into the repo root)
```
src/com/khaugully/persistence/PlatformData.java, DataStore.java, PlatformCodec.java, FileDataStore.java
src/com/khaugully/service/OrderService.java, OrderListener.java, OrderEvent.java
src/com/khaugully/app/ConsoleApp.java
test/.../service/FakeDispatcher.java, ServiceTests.java
docs/parts/part3-anup.md
```
Do **not** edit anything else. If you need a change in the base, open an Issue for Anurag.

## Start
```
git pull                                   # get Anurag's base
git checkout -b feature/anup-service
cp -r <part3 folder>/. .
./build.sh                                 # ALL SUITES PASSED (Domain + Architecture + Service)
```

## Commit plan (one small commit each, then a PR reviewed by Jaivardhan)
1. `feat(persistence): PlatformData and DataStore port`
2. `feat(persistence): PlatformCodec file format v1`
3. `feat(persistence): FileDataStore with atomic save`
4. `feat(service): OrderEvent and OrderListener`
5. `feat(service): OrderService facade`
6. `feat(app): ConsoleApp menu and demo scenario`
7. `test(service): fakes, error cases, persistence, scripted console`

## Your acceptance checklist
- [ ] Save, restart, load: orders, partners, ratings and the waiting queue survive.
- [ ] A corrupt file, a missing line and a future format version give `StorageException` naming the line, never a crash.
- [ ] Every bad input in the console prints `Error: ...` and returns to the menu.
- [ ] A listener that throws does not break order processing.
- [ ] `ArchitectureTests` still pass (`service` never imports `app`; `persistence` imports no engine).

## Viva questions you must answer
- Why is the file format a "published contract", and how would version 2 stay readable? Why not Java serialization?
- How does the atomic save (temp file then move) survive a crash in the middle of saving?
- Facade: what does `OrderService` hide? Why does it depend on `Dispatcher` and not on `DispatchService`?
- Observer: why `CopyOnWriteArrayList`, and why catch exceptions per listener?
- Why `StorageException` for a corrupt file but `InvalidInputException` for a bad quantity?
