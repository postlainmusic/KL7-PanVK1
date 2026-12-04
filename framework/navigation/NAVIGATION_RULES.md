# Navigation Framework rules

Navigation owns route intent/history only; actual rendering, spatial focus, controller input and transitions remain with Experience Engine. Route graph registration is acyclic through pre-existing parent route requirements. All callbacks and operations are owner-thread serialized. Internal route links are not arbitrary external URLs or file paths; caller must authorize OS deep link inputs. No OS process interception, hidden worker or policy authority. Verification is deferred by owner.
