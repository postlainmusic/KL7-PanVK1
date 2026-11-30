package com.postlain.kl7gpusystem.prism;

/** Activity-owned snapshot; future theme activation must rebuild or rebind consumers. */
public final class PrismRuntime {
    private PrismTheme active=PrismTheme.defaults();
    private long revision;
    public synchronized PrismTheme snapshot(){return active;}
    public synchronized long revision(){return revision;}
    public synchronized void activate(PrismTheme theme){
        if(theme==null)throw new IllegalArgumentException("theme");
        active=theme;revision++;
    }
    public synchronized void reset(){activate(PrismTheme.defaults());}
}
