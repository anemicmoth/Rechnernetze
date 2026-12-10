package stop_and_wait;

import java.io.*;
import java.net.*;

class UDPClient {
	public static void main(String args[]) throws Exception {

		BufferedReader inFromUser = new BufferedReader(new InputStreamReader(
				System.in));

		DatagramSocket clientSocket = new DatagramSocket();
		clientSocket.setSoTimeout(1000);

		InetAddress IPAddress = InetAddress.getByName("localhost");

		byte[] sendData;
		byte[] receiveData = new byte[1024];

		while(true){

			String sentence = "ping" + "\n";
			sendData = sentence.getBytes();

			DatagramPacket sendPacket = new DatagramPacket(sendData,
					sendData.length, IPAddress, 9876);
			DatagramPacket receivePacket = new DatagramPacket(receiveData,
					receiveData.length);

			boolean timeouted = false;
			long rtt = -1;
			do{
				try{
					System.out.println(sentence);
					clientSocket.send(sendPacket);
					long sendTime = System.nanoTime();

					clientSocket.receive(receivePacket);
					long receiveTime = System.nanoTime();
					rtt = (receiveTime -sendTime) / 1000;

					timeouted = false;
				}catch (SocketTimeoutException e){
					timeouted = true;
				}
			} while(timeouted);


			String modifiedSentence = new String(receivePacket.getData());
			String printableSentence = modifiedSentence.trim();

			System.out.println(printableSentence);
			System.out.println("RTT: " + rtt + "ms");
			if(!printableSentence.equals("pong"))
				break;
		}
				clientSocket.close();
	}
}
