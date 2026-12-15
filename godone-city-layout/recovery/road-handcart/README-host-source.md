# Host source integration

Include this directory's `src/main/java` once in the canonical module. Do not use `enable-handcart.init.gradle` to inject separate class directories when these sources are statically included. Existing cart ids are registered in baseline profiles so loading a saved cart does not depend on a QA flag. `godone.handcartPrototype` remains the separate temporary stand-alone cart test permission.
