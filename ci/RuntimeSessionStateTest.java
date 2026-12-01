package com.postlain.kl7gpusystem;
public final class RuntimeSessionStateTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        RuntimeSessionState.Stage s=RuntimeSessionState.Stage.CREATED;
        s=RuntimeSessionState.advance(s,RuntimeSessionState.Stage.PREFLIGHT);
        s=RuntimeSessionState.advance(s,RuntimeSessionState.Stage.PREPARED);
        s=RuntimeSessionState.advance(s,RuntimeSessionState.Stage.DISPATCHED);
        check(s!=RuntimeSessionState.Stage.RUNNING,"Handoff is not gameplay");
        check(!RuntimeSessionState.canAdvance(s,RuntimeSessionState.Stage.SUSPENDED),
            "No suspend without running confirmation");
        s=RuntimeSessionState.advance(s,RuntimeSessionState.Stage.STOPPED);
        check(!RuntimeSessionState.canAdvance(s,RuntimeSessionState.Stage.RUNNING),
            "Stopped sessions cannot resurrect");
        check(RuntimeSessionState.canAdvance(RuntimeSessionState.Stage.PREPARED,
            RuntimeSessionState.Stage.FAILED),"Preparation failure recorded");
        check(!RuntimeSessionState.canAdvance(RuntimeSessionState.Stage.FAILED,
            RuntimeSessionState.Stage.DISPATCHED),"Failure cannot be overridden");
        System.out.println("POSTLAIN Runtime Session state machine: PASS");
    }
}
