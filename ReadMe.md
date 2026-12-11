Design Pattern Architecture

Project P18 - Food Delivery Order Management System (KhauGully)

This document explains which design patterns the project uses, where each one lives, why it was chosen, and what it costs. Every pattern below is used because a second variant, a test seam or a change axis exists. Patterns we deliberately did not use are listed at the end.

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