# Design Pattern Architecture

Project P18 - Food Delivery Order Management System (KhauGully)

This document explains **which design patterns the project uses, where each one lives, why it was chosen, and what it costs**.
Every pattern below is used because a second variant, a test seam or a change axis exists. Patterns we deliberately did not use are listed at the end.

---

## 1. Architecture at a glance

```
                         +----------------------------+
                         |  Main  (composition root)  |   app/
                         +-------------+--------------+
                                       |
        +------------------+-----------+-----------+
        |                  |                       |
+-------v--------+  +------v-----------+   +-------v---------+
| Simulator      |->| OrderService     |-->| OrderListener   |   simulation/ , service/
| (ProgressPort) |  | (Facade)         |   | (Observer)      |
+----------------+  +--+-------+----+--+   +-----------------+
                       |       |    |
          +------------+       |    +--------------+
          |                    |                   |
+---------v--------+  +--------v---------+  +------v-----------+
| DispatchService  |  | PricingStrategy  |  | DataStore        |   dispatch/ , pricing/ , persistence/
| Strategy + queue |  | Strategy +       |  | Port + Adapter   |
|                  |  | Decorator        |  | (FileDataStore)  |
+---------+--------+  +--------+---------+  +------+-----------+
          |                    |                   |
+---------v--------------------v-------------------v-----------+
| DOMAIN (depends on nothing else)                             |   domain/ , failure/ , util/
| OrderStatus (state machine) | Money, typed ids | Person (sealed)|
+--------------------------------------------------------------+
```

```mermaid
flowchart TD
    Main["Main<br/>composition root, DI"] --> Service["OrderService<br/>Facade"]
    Main --> Sim["OrderProgressSimulator<br/>uses ProgressPort"]
    Sim --> Service
    Service --> Listener["OrderListener<br/>Observer"]
    Service --> Dispatch["DispatchService<br/>Strategy + FIFO queue"]
    Service --> Pricing["PricingStrategy<br/>Strategy + Decorator"]
    Service --> Store["DataStore<br/>Port and Adapter"]
    Dispatch --> Domain
    Pricing --> Domain
    Store --> Domain
    Domain["Domain<br/>State machine, value objects, sealed Person"]
```

**The dependency rule:** arrows point downward only. The domain imports nothing from the layers above it, so
a change to pricing, storage or the console can never break the model.
Nothing below `app/` knows which concrete classes were chosen: `Main` is the only place that says `new FileDataStore(...)` or `new NearestAvailableSelector()`.

| Layer | Packages | Owner |
|---|---|---|
| Wiring and UI | `app` | Anup |
| Application services | `service`, `simulation` | Anup, Jai |
| Policies (rules that change) | `dispatch`, `pricing` | Jai |
| Infrastructure | `persistence` | Anup |
| Domain (rules that must never break) | `domain`, `failure`, `util` | Team lead |

---

## 2. Pattern catalogue

| # | Pattern | Class(es) | Package | Problem it solves | Owner | Syllabus |
|---|---|---|---|---|---|---|
| 1 | Composition root and dependency injection | `Main` | `app` | One place decides concrete classes; everything else gets collaborators by constructor | Anup | M3 |
| 2 | Facade | `OrderService` | `service` | UI needs one entry point, not five subsystems | Anup | M3 |
| 3 | Observer | `OrderListener`, `OrderEvent` | `service` | Customers and restaurants must see order progress | Anup | M3 |
| 4 | Port and Adapter | `DataStore`, `FileDataStore`, `PlatformCodec` | `persistence` | Storage must be replaceable and its format a stable contract | Anup | M3, M5 |
| 5 | Strategy | `PartnerSelector`, `PricingStrategy` | `dispatch`, `pricing` | Assignment and fee rules change without touching callers | Jai | M2, M3 |
| 6 | Decorator | `SurgePricing` | `pricing` | Peak-hour surcharge added by wrapping, not subclassing | Jai | M3 |
| 7 | Role interface (Interface Segregation) | `ProgressPort` | `simulation` | Simulator needs two methods, not the whole service | Jai | M2, M3 |
| 8 | Queue / back-pressure | `DispatchService` | `dispatch` | No free partner: orders wait instead of failing | Jai | M5 |
| 9 | State machine | `OrderStatus` | `domain` | Only legal status moves are possible | Team lead | M3 |
| 10 | Value object | `Money`, `Location`, `MenuItem`, `Rating`, `EntityId` | `domain` | Always-valid, immutable, safe map keys | Team lead | M1 |
| 11 | Sealed hierarchy | `Person`, `EntityId`, `FoodDeliveryException` | `domain`, `failure` | Closed set of types the compiler can check | Team lead | M1, M4 |
| 12 | Factory method | `Order.place`, `Order.restore` | `domain` | New order and reloaded order follow different rules | Team lead | M3 |

---

## 3. Each pattern in detail

### 3.1 Composition root and dependency injection - `app/Main`
`Main` builds the whole object graph and hands it over:
```java
this.service = new OrderService(data, new NearestAvailableSelector(),
        new SurgePricing(new DistancePricing()), Clock.systemDefaultZone());
```
- **Why:** every other class depends on an interface (`PartnerSelector`, `PricingStrategy`, `DataStore`) and receives it through its constructor.
- **Benefit:** tests pass a fixed `Clock` and a fake port, so no test depends on the real time or the real file system.
- **Cost:** `Main` grows as wiring grows. That is acceptable: it is the one place allowed to know everything.

### 3.2 Facade - `service/OrderService`
The console never touches `DispatchService`, `PricingStrategy` or `PlatformData` directly. It calls `placeOrder`, `advance`, `cancel`, `rate`.
- **Why:** hides five collaborators behind about ten methods and keeps the console free of business rules.
- **Cost:** a Facade can turn into a god class. Here it only coordinates; the real rules live in `Order`, `DispatchService` and the strategies.

### 3.3 Observer - `service/OrderListener`
```java
@FunctionalInterface
public interface OrderListener { void onEvent(OrderEvent event); }
```
`OrderService` publishes an immutable `OrderEvent` after each change. The listener list is a `CopyOnWriteArrayList` (read often, changed rarely), and each call is wrapped in `try/catch` so **one broken listener cannot break the order flow or silence the others**.
- **Four decisions hidden in "publish an event":** synchronous (called on the publishing thread), immutable event, failure-isolated, no ordering guarantee between listeners.

### 3.4 Port and Adapter - `persistence/DataStore`, `FileDataStore`
```java
public interface DataStore {
    void save(PlatformData data);
    PlatformData load();
}
```
- **Port:** `DataStore` is what the program depends on. **Adapter:** `FileDataStore` translates it to a text file.
- **Serialized form is a published contract:** `PlatformCodec` documents the file format (version 1) in its Javadoc. Java built-in serialization was rejected because it ties the file to class internals; a renamed field would silently corrupt old data.
- **Crash safety:** save writes a temp file, then moves it over the real one atomically, so a crash mid-save keeps the old file.
- **Schema evolution rule:** a new format bumps `FORMAT|n`; the decoder must keep reading older versions and refuses newer ones instead of misreading them.

### 3.5 Strategy - `PartnerSelector` and `PricingStrategy`
```java
public interface PartnerSelector {
    Optional<DeliveryPartner> select(Collection<DeliveryPartner> partners, Location pickup);
}
@FunctionalInterface
public interface PricingStrategy {
    Money deliveryFee(double distanceKm, LocalTime orderTime);
}
```
- **Why:** the brief says "nearest available" today; tomorrow it may be "highest rated" or "cheapest". New rules plug in without editing `DispatchService` (Open/Closed).
- **Real second variants exist:** `NearestAvailableSelector` and `FirstAvailableSelector` implement the same contract.
- **Contract first:** the `PartnerSelector` Javadoc states precondition and postconditions before any implementation. One shared suite (`PartnerSelectorContract`) judges every implementation, and a deliberately broken **saboteur** must be caught by it. That proves the suite really tests something.
- `PricingStrategy` is a functional interface, so a strategy can also be a lambda: `(km, t) -> Money.rupees(5)`.

### 3.6 Decorator - `pricing/SurgePricing`
```java
PricingStrategy fee = new SurgePricing(new DistancePricing());   // x1.5 at 12-14 and 19-22
```
`SurgePricing` implements `PricingStrategy` **and** wraps another `PricingStrategy`. It asks the inner strategy for the base fee, then scales it if the time is inside a peak window (windows are half-open: 19:00 is peak, 14:00 is not).
- **Why not inheritance:** subclassing would need `SurgeDistancePricing`, `SurgeFlatPricing`, ... one class per combination. Decoration needs one class for all.
- **Layer order is observable:** wrapping two surge layers gives x2 then x2 again, which a test proves.

### 3.7 Role interface - `simulation/ProgressPort`
```java
public interface ProgressPort {
    OrderStatus advance(OrderId id);
    OrderStatus statusOf(OrderId id);
}
```
`OrderService implements ProgressPort`. The simulator depends only on these two methods.
- **Why:** Interface Segregation argued as a **testing** principle: the simulator is tested with a fake port and no `OrderService` at all.
- **Seam between teammates:** Jai's simulator and Anup's service meet only here.
- **Retry budget:** an `IllegalTransitionException` (for example "no partner assigned yet") is treated as temporary and retried, but only up to a budget, so a stuck order cannot retry forever.

### 3.8 Queue and back-pressure - `dispatch/DispatchService`
When no partner is free, the order goes into a FIFO `Queue`. When a partner is released (delivery, cancellation) or registered, `drain()` serves the queue in order.
- **Why not reject the order:** the customer already placed it; waiting is the honest state.
- **Thread-safety category:** the queue is **guarded by `this`**; every public method is `synchronized`.
- **Double-booking is impossible:** `DeliveryPartner.tryReserve()` is an atomic check-and-set, so even two racing threads cannot both win. A test with 50 racing orders and one partner proves exactly one assignment.

### 3.9 State machine - `domain/OrderStatus`
```java
public Set<OrderStatus> allowedNext() {
    return switch (this) {
        case PLACED    -> EnumSet.of(CONFIRMED, CANCELLED);
        case CONFIRMED -> EnumSet.of(PREPARING, CANCELLED);
        case PREPARING -> EnumSet.of(PICKED_UP);
        case PICKED_UP -> EnumSet.of(DELIVERED);
        case DELIVERED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
    };
}
```
- **Total table:** the `switch` has no `default`, so adding a new status without defining its exits is a **compile error**.
- **No scattered `if` flags:** `Order.transitionTo` asks the enum whether the move is legal. Extra rule: `PICKED_UP` requires an assigned partner.
- **Atomic step:** `Order.advance()` reads and updates the status inside one `synchronized` method, so there is no check-then-act gap.

### 3.10 Value objects - `Money`, `Location`, `MenuItem`, `Rating`, `EntityId`
- **`Money` is a `long` of paise plus a currency**, never a `double`: `0.10 + 0.20` is exactly `0.30`. It is never negative, rejects mixed currencies, and `allocate(n)` never loses a paisa.
- **Typed ids** (`OrderId`, `RestaurantId`, `CustomerId`, `PartnerId`): passing a `PartnerId` where an `OrderId` is expected does not compile, and typing `R1` as an order id is rejected at runtime.
- **Records** give value-based `equals`/`hashCode`, so ids and items are safe map keys.
- Each one validates in its constructor, so an invalid value cannot exist and no later code has to re-check it.

### 3.11 Sealed hierarchies - `Person`, `EntityId`, `FoodDeliveryException`
- `Person<I>` is `abstract sealed ... permits Customer, DeliveryPartner`: only those two kinds of person can ever exist.
- `FoodDeliveryException` is a sealed failure taxonomy with four species: `InvalidInputException` (caller error), `NotFoundException`, `IllegalTransitionException` (state machine said no), `StorageException` (infrastructure).
- **Why:** a `switch` over a sealed type is checked for completeness, and the file `data/platform.txt` being corrupt (`StorageException`) is distinguishable from a user typing a bad quantity (`InvalidInputException`).

### 3.12 Factory method - `Order.place` and `Order.restore`
The `Order` constructor is private. A new order is created with `Order.place(...)` (status `PLACED`, timeline starts). A reloaded order uses `Order.restore(...)`, which **refuses a history that contradicts the status** (the timeline must end in the current status).
- **Why:** construction decides timing and rules; two entry points make the two cases explicit and keep both under the same invariants.

---

## 4. Thread-safety map (the three safe states)

Every mutable field is **immutable**, **confined**, or **guarded by X**:

| Field | Class | Category |
|---|---|---|
| `id`, `name`, `lines`, `deliveryFee` | `Order`, `Person` | Immutable |
| `status`, `partner`, `rated`, `timeline` | `Order` | Guarded by `this` |
| `availability` | `DeliveryPartner` | Guarded by `this` |
| `location` | `Person` | Guarded by `this` |
| `menu` | `Restaurant` | Guarded by `this` |
| `ratings` | `RatingBook` | Guarded by `this` (append only) |
| `waiting` queue | `DispatchService` | Guarded by `this` |
| entity maps and id counters | `PlatformData` | `ConcurrentHashMap` / `AtomicLong` |
| listener list | `OrderService` | `CopyOnWriteArrayList` |
| simulator worker threads | `OrderProgressSimulator` | Own daemon pool, never shares mutable state except through `ProgressPort` |

---

## 5. Patterns we deliberately did not use

| Pattern | Why not |
|---|---|
| Singleton | Hidden global state and untestable; `Main` creates one instance and passes it where needed. |
| Abstract Factory | There is no family of related products to build. |
| Builder | Constructors take few parameters and validate in the compact constructor; nothing needs step-by-step rules. |
| Visitor | The type hierarchies are tiny and sealed `switch` already covers the need. |
| Java built-in serialization | Ties the file to class internals; replaced by a documented text format. |

A pattern is only added when a second variant, a test seam or a real change axis exists. Adding one earlier is "pattern-itis".

---

## 6. How to explain it in the viva (30 seconds)

> The model at the bottom guarantees its own rules: money is exact, ids are typed, and the status machine rejects illegal moves.
> Above it, anything that may change is behind an interface: assignment and pricing are strategies, storage is a port with a file adapter, and the simulator sees only a two-method port.
> `OrderService` is a facade so the console stays thin, and `Main` is the only place that wires concrete classes together.
> Because dependencies only point downward, each of us could build and test our own layer with fakes and merge without conflicts.
