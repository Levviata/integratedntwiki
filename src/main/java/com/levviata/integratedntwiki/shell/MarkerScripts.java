package com.levviata.integratedntwiki.shell;

/**
 * The JavaScript the marker system runs inside the wiki page (through {@code PageQuery}, the same channel the clipboard
 * bridge uses). Pure strings, so the exact text that ships is also what the browser-level tests run.
 * <p>
 * Why the page and not Minecraft-side coordinates: the shell only knows pixels of an off-screen texture, which change
 * with the GUI scale, the shell scale and the page zoom, and say nothing about what is on the page. The page itself can
 * say what is there, so a position is described by content (see {@link Marker.Position}):
 * <ol>
 *   <li>the nearest <b>heading with an id</b> above the position (MediaWiki gives every section one), and the distance below it;</li>
 *   <li>the <b>text block</b> (paragraph, list item, table cell, ...) at the position: its first 120 characters and the distance below its top;</li>
 *   <li>the <b>scroll ratio</b>, only when neither can be found any more.</li>
 * </ol>
 * Only the main content of the page is searched ({@code #content} and friends), never the sidebar or its sticky table of
 * contents, whose positions depend on the scroll position. The page's {@code scroll-padding-top} (the sticky header on
 * Vector 2022) is honoured so the marked line is not hidden under it.
 * <p>
 * Restoring is exact when the block is found inside its section, "text" when the block is found but its section is gone,
 * "section" when only the section is left, "approx" when only the ratio is. A restore also watches for late layout
 * changes (images, fonts, scripts) for three seconds and re-applies the position, and stops the moment the user scrolls,
 * clicks or presses a key.
 */
public final class MarkerScripts {
    private MarkerScripts() {}

    /**
     * Run once per page load (not a query: nothing is returned). Remembers what the last right-click was on, so
     * "Add marker here" can mark the place that was right-clicked without any coordinate arithmetic on the Minecraft side.
     * It only records; it never changes or cancels the event.
     */
    public static final String CONTEXT_HOOK = "(function(){if(window.__ntwHook)return;window.__ntwHook=true;"
            + "document.addEventListener('contextmenu',function(e){window.__ntwCtx={el:e.target,t:Date.now()};},true);})();";

    /** Shared by capture and restore (each runs in its own function, so the helpers are repeated in both). */
    private static final String HELPERS = """
            var BLOCKS='p,li,dd,dt,td,th,pre,blockquote,figcaption,caption,h1,h2,h3,h4,h5,h6';
            var HEADS='h1,h2,h3,h4,h5,h6';
            function norm(s){return String(s||'').replace(/[ \\t\\r\\n\\f\\u00a0]+/g,' ').trim();}
            function sy(){return window.pageYOffset||document.documentElement.scrollTop||0;}
            function pad(){var v=parseFloat(getComputedStyle(document.documentElement).scrollPaddingTop);return isFinite(v)&&v>0?v:0;}
            function top(el){return el.getBoundingClientRect().top+sy();}
            function maxScroll(){return Math.max(0,document.documentElement.scrollHeight-window.innerHeight);}
            function root(){var ids=['content','mw-content-text','bodyContent'];
              for(var i=0;i<ids.length;i++){var e=document.getElementById(ids[i]);if(e)return e;}
              return document.querySelector('main,[role=main]')||document.body||document.documentElement;}
            function leaf(el){return !el.querySelector(BLOCKS);}
            function headId(h){if(h.id)return h.id;var c=h.querySelector('[id]');return c?c.id:'';}
            function level(h){return parseInt(h.tagName.charAt(1),10)||6;}
            """;

    /**
     * Body for {@code PageQuery.ask}: describes the position the user means and returns it as {@code key=value&key=value}
     * (percent-encoded; keys {@code u} address, {@code ti} page title, then the position keys of {@link MarkerCodec}).
     *
     * @param atRightClick true: the block that was right-clicked (falls back to the view when nothing fresh was recorded);
     *                     false: the line at the top of the visible page
     */
    public static String captureBody(boolean atRightClick) {
        return HELPERS + """
            var click=%CLICK%;
            var p=pad(), R=root(), blk=null, bo=0, refAbs;
            if(click){var c=window.__ntwCtx;
              if(c&&c.el&&c.el.isConnected&&Date.now()-c.t<120000){
                var e=c.el;if(e.nodeType!==1)e=e.parentElement;
                while(e&&e!==document.body&&e!==document.documentElement){
                  if(!R.contains(e))break; // a right-click in the sidebar or header is not a place in the article
                  if(e.matches(BLOCKS)&&norm(e.textContent)){blk=e;break;}e=e.parentElement;}}}
            if(blk){bo=-16;}
            else{
              var all=R.querySelectorAll(BLOCKS),line=p+2;
              for(var i=0;i<all.length;i++){var el=all[i];
                var r=el.getBoundingClientRect();if(r.height<=0||r.bottom<=line)continue;
                if(!leaf(el)||!norm(el.textContent))continue;blk=el;break;}
            }
            var bt;
            if(blk){bt=top(blk);refAbs=click&&bo===-16?bt+bo:sy()+p;bo=refAbs-bt;}
            else{refAbs=sy()+p;bt=refAbs;}
            var best=null,bestTop=-1e9,hs=R.querySelectorAll(HEADS);
            for(var j=0;j<hs.length;j++){var h=hs[j];if(!headId(h))continue;var ht=top(h);
              if(ht<=bt+2&&ht>=bestTop){best=h;bestTop=ht;}}
            var ty=Math.max(0,refAbs-p),ms=maxScroll(),out=[];
            function put(k,v){out.push(k+'='+encodeURIComponent(String(v)));}
            put('u',location.href.split('#')[0]);
            put('ti',document.title||'');
            put('a',best?headId(best):'');
            put('h',best?norm((best.querySelector('.mw-headline')||best).textContent):'');
            put('t',blk?norm(blk.textContent).substring(0,120):'');
            put('so',best?Math.round(refAbs-bestTop):Math.round(ty));
            put('bo',Math.round(bo));
            put('r',ms>0?Math.min(1,ty/ms):0);
            put('y',Math.round(ty));
            return out.join('&');
            """.replace("%CLICK%", Boolean.toString(atRightClick));
    }

    /**
     * Body for {@code PageQuery.ask}: scrolls to a position (the {@link MarkerCodec#encodePosition} text, which is plain
     * ASCII and cannot break out of the string literal) and returns how well it was found: {@code exact}, {@code text},
     * {@code section} or {@code approx}. An empty answer means the script failed.
     */
    public static String restoreBody(Marker.Position position) {
        return HELPERS + """
            var P={};'%DATA%'.split('&').forEach(function(kv){var i=kv.indexOf('=');if(i>0){
              try{P[kv.substring(0,i)]=decodeURIComponent(kv.substring(i+1).replace(/\\+/g,' '));}catch(e){}}});
            var so=parseFloat(P.so)||0,bo=parseFloat(P.bo)||0,ratio=parseFloat(P.r)||0,sy0=parseFloat(P.y)||0,txt=P.t||'';
            function find(id){var e=document.getElementById(id);if(e)return e;
              try{e=document.getElementById(decodeURIComponent(id));}catch(x){}return e;}
            function resolve(){
              var R=root(),p=pad(),h=P.a?find(P.a):null,hh=null,ht=0,secTop=-1e9,secBottom=1e9;
              if(h){hh=h.closest(HEADS)||h;ht=top(hh);secTop=ht-2;
                if(/^H[1-6]$/.test(hh.tagName)){var lv=level(hh),hs=R.querySelectorAll(HEADS);
                  for(var i=0;i<hs.length;i++){var x=hs[i];
                    if((hh.compareDocumentPosition(x)&Node.DOCUMENT_POSITION_FOLLOWING)&&level(x)<=lv){secBottom=top(x);break;}}}}
              var best=null,bestIn=false,bestD=1e18;
              if(txt){var expect=h?ht+so-bo:sy0+p-bo,all=R.querySelectorAll(BLOCKS);
                for(var k=0;k<all.length;k++){var el=all[k];if(!leaf(el))continue;
                  var t=norm(el.textContent);if(t.length===0||t.indexOf(txt)!==0)continue;
                  var bt=top(el),inSec=h?(bt>=secTop&&bt<secBottom):!P.a,d=Math.abs(bt-expect);
                  if((inSec&&!bestIn)||(inSec===bestIn&&d<bestD)){best=el;bestIn=inSec;bestD=d;}}}
              var y,q,ms=maxScroll();
              if(best){var bh=best.getBoundingClientRect().height,off=Math.max(-200,Math.min(bo,bh));
                y=top(best)+off-p;q=(!P.a||bestIn)?'exact':'text';}
              else if(h){var sh=(secBottom<1e8?secBottom:document.documentElement.scrollHeight)-ht;
                y=ht+Math.max(0,Math.min(so,sh))-p;q='section';}
              else{y=ratio*ms;q=(!P.a&&!txt&&sy0===0)?'exact':'approx';}
              return {y:Math.max(0,Math.min(y,ms)),q:q};}
            function apply(y){window.scrollTo({top:y,left:window.pageXOffset,behavior:'instant'});}
            if(window.__ntwGuard)window.__ntwGuard.stop();
            var first=resolve();apply(first.y);
            var g={done:false,timers:[],pending:false},evs=['wheel','keydown','mousedown','pointerdown','touchstart'],until=Date.now()+3000;
            g.stop=function(){if(g.done)return;g.done=true;g.timers.forEach(clearTimeout);
              evs.forEach(function(n){window.removeEventListener(n,g.stop,true);});
              window.removeEventListener('load',later);document.removeEventListener('load',later,true);
              if(window.__ntwGuard===g)window.__ntwGuard=null;};
            function again(){g.pending=false;if(g.done)return;if(Date.now()>until){g.stop();return;}
              var r=resolve();if(Math.abs(sy()-r.y)>2)apply(r.y);}
            function later(){if(g.done||g.pending)return;g.pending=true;g.timers.push(setTimeout(again,60));}
            evs.forEach(function(n){window.addEventListener(n,g.stop,true);});
            window.addEventListener('load',later);document.addEventListener('load',later,true);
            [250,700,1400,2200,2900,3100].forEach(function(ms){g.timers.push(setTimeout(again,ms));});
            window.__ntwGuard=g;
            return first.q;
            """.replace("%DATA%", MarkerCodec.encodePosition(position));
    }
}
