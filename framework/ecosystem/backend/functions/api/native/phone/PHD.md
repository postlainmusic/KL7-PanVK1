# Provider-backed phone verification endpoints

- `start.js` POST, requires opted-in user and owner configured private service binding, otherwise 503.
- `confirm.js` POST, validates challenge through trusted provider before updating D1, never accepts client verified flag.
