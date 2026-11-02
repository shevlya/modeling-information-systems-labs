import jade.core.Agent;
import jade.core.AID;
import jade.core.behaviours.*;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import jade.domain.DFService;
import jade.domain.FIPAException;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;

public class RouteAgent extends Agent {
    private String destination;
    private int travelTime;
    private int price;
    
    private AID[] passengerAgents;
    private boolean isAccepted = false;

    protected void setup() {
        System.out.println("Hallo! Route-agent " + getAID().getName() + " is ready.");

        Object[] args = getArguments();
        if (args != null && args.length >= 3) {
            destination = (String) args[0];
            travelTime = Integer.parseInt((String) args[1]);
            price = Integer.parseInt((String) args[2]);

            System.out.println("Destination: " + destination);
            System.out.println("Travel time: " + travelTime + " hours");
            System.out.println("Price: " + price);

            DFAgentDescription dfd = new DFAgentDescription();
            dfd.setName(getAID());
            ServiceDescription sd = new ServiceDescription();
            sd.setType("Route");
            sd.setName("JADE-route-passenger");
            dfd.addServices(sd);
            try {
                DFService.register(this, dfd);
            } catch (FIPAException fe) {
                fe.printStackTrace();
            }

            addBehaviour(new TickerBehaviour(this, 30000) {
                protected void onTick() {
                    if (!isAccepted) {
                        System.out.println(getAID().getName() + " searching for passengers (destination: " + destination + ")");
                        
                        DFAgentDescription template = new DFAgentDescription();
                        ServiceDescription sd = new ServiceDescription();
                        sd.setType("Passenger");
                        template.addServices(sd);
                        
                        try {
                            DFAgentDescription[] result = DFService.search(myAgent, template);
                            System.out.println("Found " + result.length + " passenger agents");
                            passengerAgents = new AID[result.length];
                            for (int i = 0; i < result.length; ++i) {
                                passengerAgents[i] = result[i].getName();
                                System.out.println("  - " + passengerAgents[i].getLocalName());
                            }
                        } catch (FIPAException fe) {
                            fe.printStackTrace();
                        }

                        if (passengerAgents != null && passengerAgents.length > 0) {
                            myAgent.addBehaviour(new RequestPerformer());
                        }
                    }
                }
            });

            addBehaviour(new GetRouteResponse());
        } else {
            System.out.println("Route-agent " + getAID().getName() + " was refused - no parameters");
            doDelete();
        }
    }

    private class GetRouteResponse extends CyclicBehaviour {
        public void action() {
            MessageTemplate mt = MessageTemplate.MatchPerformative(ACLMessage.REFUSE);
            ACLMessage msg = myAgent.receive(mt);
            
            if (msg != null) {
                System.out.println(getAID().getName() + ": link broken by " + 
                    msg.getSender().getLocalName() + ": " + msg.getContent());
                isAccepted = false;
                System.out.println(getAID().getName() + " resumes searching for passengers");
            }
            block();
        }
    }

    private class RequestPerformer extends Behaviour {
        private AID bestPassenger;
        private int repliesCnt = 0;
        private MessageTemplate mt;
        private int step = 0;
        private ACLMessage lastReply;

        public void action() {
            switch (step) {
                case 0:
                    ACLMessage propose = new ACLMessage(ACLMessage.PROPOSE);
                    for (int i = 0; i < passengerAgents.length; ++i) {
                        propose.addReceiver(passengerAgents[i]);
                    }
                    propose.setContent(destination + ";" + travelTime + ";" + price);
                    propose.setConversationId("Route-Passenger");
                    propose.setReplyWith("propose" + System.currentTimeMillis());
                    myAgent.send(propose);

                    mt = MessageTemplate.and(
                        MessageTemplate.MatchConversationId("Route-Passenger"),
                        MessageTemplate.MatchInReplyTo(propose.getReplyWith())
                    );
                    step = 1;
                    break;

                case 1:
                    ACLMessage reply = myAgent.receive(mt);
                    if (reply != null) {
                        if (reply.getPerformative() == ACLMessage.ACCEPT_PROPOSAL) {
                            System.out.println(getAID().getName() + " was accepted by " + 
                                reply.getSender().getLocalName());
                            bestPassenger = reply.getSender();
                            isAccepted = true;
                            step = 2;
                        } else {
                            repliesCnt++;
                            if (repliesCnt >= passengerAgents.length) {
                                System.out.println(getAID().getName() + " was rejected by all passengers");
                                step = 3;
                            }
                        }
                    } else {
                        block();
                    }
                    break;

                case 2:
                    if (bestPassenger != null) {
                        ACLMessage confirm = new ACLMessage(ACLMessage.INFORM);
                        confirm.addReceiver(bestPassenger);
                        confirm.setContent(destination + ";" + travelTime + ";" + price);
                        confirm.setConversationId("Route-Passenger");
                        confirm.setReplyWith("confirm" + System.currentTimeMillis());
                        myAgent.send(confirm);
                        System.out.println(getAID().getName() + " confirmed route with " + bestPassenger.getLocalName());
                    }
                    step = 3;
                    break;

                case 3:
                    break;
            }
        }

        public boolean done() {
            return step == 3;
        }
    }

    protected void takeDown() {
        try {
            DFService.deregister(this);
        } catch (FIPAException fe) {
            fe.printStackTrace();
        }
        System.out.println("Route-agent " + getAID().getName() + " terminating.");
    }
}