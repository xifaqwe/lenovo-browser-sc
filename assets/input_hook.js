(function(){
  if(window.__ashInputHook)return;
  window.__ashInputHook=1;
  var active=null,state=null,anchor=0,cursor=0;
  function editable(e){
    if(!e||!e.tagName)return false;
    if(e.tagName==='TEXTAREA')return true;
    if(e.tagName!=='INPUT')return false;
    var t=(e.getAttribute('type')||'text').toLowerCase();
    return /^(text|search|url|tel|email|password|number)?$/.test(t);
  }
  function live(){return !!(active&&document.documentElement.contains(active)&&state);}
  function clamp(n){
    var len=String(active.value||'').length;
    n=Math.max(0,Math.min(n,len));
    return n;
  }
  function sync(){state={s:Math.min(anchor,cursor),e:Math.max(anchor,cursor)};}
  function setValue(v,s,e,type){
    var p=active.tagName==='INPUT'?HTMLInputElement.prototype:HTMLTextAreaElement.prototype;
    var d=Object.getOwnPropertyDescriptor(p,'value');
    d.set.call(active,v);
    try{active.setSelectionRange(s,e);}catch(x){}
    try{active.dispatchEvent(new InputEvent('input',{bubbles:true,inputType:type||'insertText'}));}catch(x){try{active.dispatchEvent(new Event('input',{bubbles:true}));}catch(y){}}
    try{active.dispatchEvent(new Event('change',{bubbles:true}));}catch(y){}
  }
  function insert(text){
    if(!live())return false;
    text=String(text==null?'':text);
    if(active.tagName==='INPUT')text=text.replace(/[\r\n]+/g,' ');
    var v=String(active.value||''),s=state.s,e=state.e;
    if(s<0)s=0;if(s>v.length)s=v.length;if(e<s||e>v.length)e=s;
    var nv=v.slice(0,s)+text+v.slice(e);
    if(active.maxLength>0&&nv.length>active.maxLength)nv=nv.substring(0,active.maxLength);
    anchor=cursor=Math.min(s+text.length,nv.length);sync();
    setValue(nv,anchor,cursor,'insertText');
    return true;
  }
  window.__miniInsert=insert;
  window.__miniBack=function(){
    if(!live())return false;
    var v=String(active.value||''),s=state.s,e=state.e;
    if(s!==e){v=v.slice(0,s)+v.slice(e);anchor=cursor=s;sync();setValue(v,anchor,cursor,'deleteContentBackward');return true;}
    if(s<=0)return false;
    var p=s-1,c=v.charCodeAt(p);
    if(c>=0xDC00&&c<=0xDFFF&&p>0)p--;
    v=v.slice(0,p)+v.slice(s);anchor=cursor=p;sync();setValue(v,anchor,cursor,'deleteContentBackward');return true;
  };
  window.__miniSelectAll=function(){
    if(!live())return false;
    var v=String(active.value||'');anchor=0;cursor=v.length;sync();
    try{active.setSelectionRange(0,v.length);}catch(x){}
    return true;
  };
  window.__miniMove=function(delta,extend){
    if(!live())return false;
    delta=delta<0?-1:1;
    if(extend){cursor=clamp(cursor+delta);}
    else{
      var pos;
      if(anchor!==cursor)pos=delta<0?Math.min(anchor,cursor):Math.max(anchor,cursor);
      else pos=cursor+delta;
      anchor=cursor=clamp(pos);
    }
    sync();
    try{active.setSelectionRange(state.s,state.e);}catch(x){}
    return true;
  };
  window.__miniCopy=function(cut){
    if(!live())return '';
    var v=String(active.value||'');
    if(state.e<=state.s)return '';
    var txt=v.slice(state.s,state.e);
    if(cut){
      var nv=v.slice(0,state.s)+v.slice(state.e);
      anchor=cursor=state.s;sync();
      setValue(nv,anchor,cursor,'deleteContentBackward');
    }
    return txt;
  };
  window.__miniEnter=function(){
    if(!active)return false;
    if(active.tagName==='TEXTAREA')return insert('\n');
    var form=active.form;
    try{active.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true}));}catch(x){}
    if(form){try{if(form.requestSubmit)form.requestSubmit();else form.submit();}catch(x){}}
    else{try{active.blur();}catch(x){}}
    return true;
  };
  document.addEventListener('focusin',function(ev){
    var e=ev.target;
    if(!editable(e)||e.disabled||e.readOnly)return;
    try{e.setAttribute('inputmode','none');}catch(x){}
    active=e;
    var n=(e.value||'').length,a=e.selectionStart,b=e.selectionEnd;
    anchor=typeof a==='number'?a:n;
    cursor=typeof b==='number'?b:n;
    sync();
    try{e.blur();}catch(x){}
    var ty=e.tagName==='TEXTAREA'?'text':((e.getAttribute('type')||'text').toLowerCase());
    try{window.MiniKeyboard.focused(ty);}catch(x){}
  },true);
  document.addEventListener('mousedown',function(ev){
    if(active&&ev.target!==active&&!editable(ev.target)){
      try{window.MiniKeyboard.dismiss();}catch(x){}
    }
  },true);
})();
