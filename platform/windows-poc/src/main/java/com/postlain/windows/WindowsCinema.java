package com.postlain.windows;

import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import com.postlain.kl7gpusystem.prism.PrismTheme;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import java.util.regex.*;
import javax.imageio.ImageIO;
import javax.swing.*;

final class WindowsCinema {
    private static final String ENDPOINT="https://postlain-cinema-api.postlain-music.workers.dev/v1/youtube/search";
    private static final Pattern OBJECT=Pattern.compile("\\{(?:\"(?:\\\\.|[^\"\\\\])*\"|[^{}\"])*\\}");
    private static final Pattern FIELD=Pattern.compile("\"((?:\\\\.|[^\"\\\\])*)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    record Video(String id,String title,String channel,String duration) {}
    static List<Video> parse(String json) {
        ArrayList<Video> result=new ArrayList<>(); Matcher objects=OBJECT.matcher(json);
        while(objects.find()&&result.size()<24){
            Map<String,String> fields=new HashMap<>();Matcher matcher=FIELD.matcher(objects.group());
            while(matcher.find())fields.put(matcher.group(1),decode(matcher.group(2)));
            String id=fields.getOrDefault("videoId","");
            if(id.matches("[A-Za-z0-9_-]{11}")) result.add(new Video(id,fields.getOrDefault("title","YouTube"),fields.getOrDefault("channel",""),fields.getOrDefault("duration","")));
        }
        return result;
    }
    private static String decode(String raw){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<raw.length();i++){char c=raw.charAt(i);if(c!='\\'){b.append(c);continue;}if(++i>=raw.length())break;char n=raw.charAt(i);
            if(n=='u'&&i+4<raw.length()){try{b.append((char)Integer.parseInt(raw.substring(i+1,i+5),16));i+=4;}catch(NumberFormatException ignored){}}
            else if(n=='n'||n=='t'||n=='r'||n=='b'||n=='f')b.append(' ');else b.append(n);}
        return b.toString();
    }
    static List<Video> search(String query,String category,String region) throws IOException {
        return parse(new String(fetch(ENDPOINT+"?region="+URLEncoder.encode(region,StandardCharsets.UTF_8)+"&limit=24&q="+URLEncoder.encode(query,StandardCharsets.UTF_8)+"&category="+URLEncoder.encode(category,StandardCharsets.UTF_8),1024*1024),StandardCharsets.UTF_8));
    }
    private static byte[] fetch(String url,int max)throws IOException{
        HttpURLConnection conn=(HttpURLConnection)URI.create(url).toURL().openConnection();
        conn.setConnectTimeout(4500);conn.setReadTimeout(6500);conn.setInstanceFollowRedirects(false);
        try{if(conn.getResponseCode()!=200)throw new IOException("HTTP "+conn.getResponseCode());
            try(InputStream in=conn.getInputStream()){byte[] b=in.readNBytes(max+1);if(b.length>max)throw new IOException("Response too large");return b;}
        }finally{conn.disconnect();}
    }
    static JPanel panel(PrismTheme theme,LinguaRuntime lingua,JFrame window){
        boolean vi="vi".equals(lingua.locale().getLanguage());
        Color text=new Color(theme.text,true), accent=new Color(theme.accent,true);
        JPanel panel=new JPanel(new BorderLayout(12,14));panel.setOpaque(false);
        JPanel header=new JPanel(new BorderLayout(10,8));header.setOpaque(false);
        JTextField query=new JTextField();query.setFont(new Font("Segoe UI",Font.PLAIN,22));query.setForeground(text);query.setCaretColor(text);query.setBackground(new Color(0x162334));
        JButton search=new JButton(vi?"Tìm kiếm":"Search");
        String[] categories={"Explore","Trending","Music","Gaming","Live","Chill / Lo-fi","Shorts / Vertical"};
        JComboBox<String> category=new JComboBox<>(categories);
        JPanel controls=new JPanel(new BorderLayout(8,0));controls.setOpaque(false);controls.add(category,BorderLayout.WEST);controls.add(query,BorderLayout.CENTER);controls.add(search,BorderLayout.EAST);header.add(controls,BorderLayout.CENTER);
        JLabel status=new JLabel(vi?"Khám phá video":"Discover videos");status.setForeground(text);header.add(status,BorderLayout.SOUTH);
        panel.add(header,BorderLayout.NORTH);
        DefaultListModel<Video> model=new DefaultListModel<>();JList<Video> results=new JList<>(model);
        results.setOpaque(false);results.setLayoutOrientation(JList.HORIZONTAL_WRAP);results.setVisibleRowCount(-1);results.setFixedCellWidth(280);results.setFixedCellHeight(188);results.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Map<String,BufferedImage> images=new HashMap<>();
        results.setCellRenderer((list,v,index,selected,focus)->{
            JPanel card=new JPanel(new BorderLayout(0,5));card.setBackground(new Color(0x162334));card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(4,4,4,4),BorderFactory.createLineBorder(selected?accent:new Color(0x23374e),selected?3:1,true)));
            JPanel poster=new JPanel(){protected void paintComponent(Graphics raw){super.paintComponent(raw);BufferedImage image=images.get(v.id());if(image!=null){Graphics2D g=(Graphics2D)raw.create();try{WindowsArtwork.cover(g,image,0,0,getWidth(),getHeight());}finally{g.dispose();}}}};
            poster.setBackground(new Color(0x263b52));poster.setPreferredSize(new Dimension(260,124));card.add(poster,BorderLayout.CENTER);
            JLabel title=new JLabel(v.title());title.setFont(new Font("Segoe UI",Font.BOLD,16));title.setForeground(text);
            JLabel meta=new JLabel(v.channel()+"  ·  "+v.duration());meta.setForeground(new Color(0xaabbd0));
            JPanel details=new JPanel(new GridLayout(2,1));details.setOpaque(false);details.add(title);details.add(meta);card.add(details,BorderLayout.SOUTH);return card;
        });
        JScrollPane scroll=new JScrollPane(results);scroll.setOpaque(false);scroll.getViewport().setOpaque(false);scroll.setBorder(null);panel.add(scroll,BorderLayout.CENTER);
        JPanel keyboard=new JPanel(new GridLayout(4,10,6,6));keyboard.setOpaque(false);
        for(char c:"ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray()){JButton key=new JButton(String.valueOf(c));key.addActionListener(e->query.setText(query.getText()+c));keyboard.add(key);}
        JButton space=new JButton("Space"),back=new JButton("⌫"),clear=new JButton(vi?"Xóa":"Clear"),enter=new JButton(vi?"Tìm":"Search");
        space.addActionListener(e->query.setText(query.getText()+" "));back.addActionListener(e->{String q=query.getText();if(!q.isEmpty())query.setText(q.substring(0,q.length()-1));});clear.addActionListener(e->query.setText(""));enter.addActionListener(e->search.doClick());
        keyboard.add(space);keyboard.add(back);keyboard.add(clear);keyboard.add(enter);keyboard.setVisible(false);
        JPanel lower=new JPanel(new BorderLayout(0,8));lower.setOpaque(false);
        JButton toggle=new JButton(vi?"Bàn phím":"Keyboard");toggle.addActionListener(e->{keyboard.setVisible(!keyboard.isVisible());lower.revalidate();});lower.add(toggle,BorderLayout.NORTH);lower.add(keyboard,BorderLayout.CENTER);panel.add(lower,BorderLayout.SOUTH);
        final int[] generation={0};
        Runnable run=()->{
            String q=query.getText().trim();if(q.length()>90){status.setText(vi?"Tối đa 90 ký tự":"Maximum 90 characters");return;}
            int gen=++generation[0];String cat=String.valueOf(category.getSelectedItem());search.setEnabled(false);status.setText(vi?"Đang tải…":"Loading…");
            new SwingWorker<List<Video>,Void>() {
                protected List<Video> doInBackground()throws Exception{return parse(new String(fetch(ENDPOINT+"?region=VN&limit=24&q="+URLEncoder.encode(q,StandardCharsets.UTF_8)+"&category="+URLEncoder.encode(cat,StandardCharsets.UTF_8),1024*1024),StandardCharsets.UTF_8));}
                protected void done(){if(gen!=generation[0])return;search.setEnabled(true);try{List<Video> list=get();model.clear();images.clear();for(Video v:list)model.addElement(v);status.setText(list.isEmpty()?(vi?"Không có kết quả":"No results"):list.size()+(vi?" video":" videos"));if(!list.isEmpty())results.setSelectedIndex(0);
                    new SwingWorker<Void,Map.Entry<String,BufferedImage>>(){
                        protected Void doInBackground(){for(Video v:list){if(isCancelled())break;try{BufferedImage image=ImageIO.read(new ByteArrayInputStream(fetch("https://i.ytimg.com/vi/"+v.id()+"/hqdefault.jpg",512*1024)));if(image!=null)publish(Map.entry(v.id(),image));}catch(Exception ignored){}}return null;}
                        protected void process(List<Map.Entry<String,BufferedImage>> chunks){if(gen!=generation[0]){cancel(true);return;}for(var item:chunks)images.put(item.getKey(),item.getValue());results.repaint();}
                    }.execute();
                }catch(Exception e){status.setText(vi?"Không tải được. Thử lại.":"Unable to load. Try again.");}}
            }.execute();
        };
        search.addActionListener(e->run.run());query.addActionListener(e->run.run());category.addActionListener(e->run.run());
        Runnable play=()->{Video v=results.getSelectedValue();if(v==null)return;try{List<String> queue=new ArrayList<>();for(int i=0;i<model.size();i++)queue.add(model.get(i).id());WindowsPlayer.open("youtube",queue,results.getSelectedIndex());}catch(Exception e){status.setText(vi?"Không mở được video":"Unable to open video");}};
        results.getInputMap().put(KeyStroke.getKeyStroke("ENTER"),"play");results.getActionMap().put("play",new AbstractAction(){public void actionPerformed(java.awt.event.ActionEvent e){play.run();}});
        results.addMouseListener(new java.awt.event.MouseAdapter(){public void mouseClicked(java.awt.event.MouseEvent e){if(e.getClickCount()==2&&results.locationToIndex(e.getPoint())>=0)play.run();}});
        JButton playButton=new JButton(vi?"Phát video":"Play video");playButton.addActionListener(e->play.run());lower.add(playButton,BorderLayout.SOUTH);
        panel.addHierarchyListener(e->{if((e.getChangeFlags()&java.awt.event.HierarchyEvent.SHOWING_CHANGED)!=0&&panel.isShowing()&&generation[0]==0&&!Boolean.getBoolean("postlain.window.fixture"))run.run();});
        return panel;
    }
}
